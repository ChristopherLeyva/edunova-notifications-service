package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import reactor.core.publisher.*;
import reactor.test.StepVerifier;

class SecurityReplayIntegrationTest extends IntegrationTest {
    @Autowired ManageConversationsUseCase conversationService;
    @Autowired ConversationRepositoryPort conversations;
    @Autowired ProcessNotificationEventUseCase eventService;
    @Autowired NotificationEventRepositoryPort events;
    @Autowired ProcessNotificationQueueUseCase queueService;
    @Autowired NotificationQueueRepositoryPort queue;
    @Autowired MobileDeviceRepositoryPort mobileDevices;
    @Autowired MobileSessionRepositoryPort mobileSessions;
    @MockitoSpyBean NotificationHistoryRepositoryPort history;
    @MockitoBean InstitutionClientPort institutions;

    @Test void concurrentConversationRetriesCreateOneAggregateAndTenantKeysRemainIndependent() {
        UUID tenant=UUID.randomUUID(), other=UUID.randomUUID(), owner=UUID.randomUUID(), parent=UUID.randomUUID();
        when(institutions.getInstitution(any())).thenAnswer(inv->Mono.just(new InstitutionProfile(inv.getArgument(0),
                "TEST", "Test school",null,null,null,null,null,null,true)));
        when(userClient.getUserForAuthorization(any())).thenAnswer(inv->Mono.deferContextual(context->Mono.just(
                new UserProfile(inv.getArgument(0),null,null,context.<UUID>get(RequestTenant.KEY).toString(),true))));
        String key=UUID.randomUUID().toString();
        List<Conversation> results=Flux.range(0,12).flatMap(i->create(tenant,owner,parent,"Title",key),12).collectList().block();
        assertThat(results).hasSize(12);
        assertThat(results.stream().map(Conversation::getId).distinct()).hasSize(1);
        UUID id=results.getFirst().getId();
        assertThat(db.sql("SELECT count(*) FROM conversations WHERE tenant_id=$1 AND id=$2")
                .bind(0,tenant).bind(1,id).map(row->row.get(0,Long.class)).one().block()).isEqualTo(1);
        assertThat(db.sql("SELECT count(*) FROM conversation_participants WHERE conversation_id=$1 AND tenant_id=$2")
                .bind(0,id).bind(1,tenant).map(row->row.get(0,Long.class)).one().block()).isEqualTo(2);
        assertThat(create(other,owner,parent,"Title",key).block().getId()).isNotEqualTo(id);
        StepVerifier.create(create(tenant,owner,parent,"Different payload",key)).expectError(BusinessException.class).verify();
        StepVerifier.create(conversations.findByTenantIdAndId(other,id)
                .contextWrite(context->context.put(RequestTenant.KEY,other))).verifyComplete();
        // Legacy callers also receive stable creation identities without a header.
        UUID legacyParent = UUID.randomUUID();
        assertThat(create(tenant,owner,legacyParent,"Legacy",null).block().getId())
                .isEqualTo(create(tenant,owner,legacyParent,"Legacy",null).block().getId());
    }
    private Mono<Conversation> create(UUID tenant,UUID owner,UUID parent,String title,String key) {
        var auth=new UsernamePasswordAuthenticationToken(owner.toString(),null,List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR")));
        return conversationService.createConversation(title,"direct",owner,new UUID[]{owner,parent},key)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))
                .contextWrite(context->context.put(RequestTenant.KEY,tenant));
    }
    @Test void replayingTheSamePersistedEventKeepsOneProcessedRowAndItsTimestamp() {
        UUID tenant=UUID.randomUUID();var event=new NotificationEvent();
        event.setTenantId(tenant);event.setEventType("ABSENCE");event.setSourceService("attendance");
        event.setPayload("{\"eventId\":\""+UUID.randomUUID()+"\"}");
        event.enqueue(3, LocalDateTime.now());
        var saved=events.save(event).block();
        StepVerifier.create(eventService.processEvent(saved)).verifyComplete();
        var processedAt=saved.getProcessedAt();
        StepVerifier.create(eventService.processEvent(saved)).verifyComplete();
        assertThat(saved.getProcessedAt()).isEqualTo(processedAt);
        assertThat(db.sql("SELECT count(*) FROM notification_events WHERE id=$1 AND tenant_id=$2 AND status='PROCESSED'")
                .bind(0,saved.getId()).bind(1,tenant).map(row->row.get(0,Long.class)).one().block()).isEqualTo(1);
    }
    @Test void queueFailureRollsBackAndRetryAndReplayKeepOneQueueAndHistoryRecord() {
        UUID tenant=UUID.randomUUID();
        var item=new NotificationQueue(UUID.randomUUID(),"web","general","normal","Title","Body");item.setTenantId(tenant);
        item=queue.save(item).block();UUID id=item.getId();
        UUID historyId=UUID.randomUUID();
        db.sql("INSERT INTO notification_history(id,tenant_id,queue_id,recipient_id,channel,title,body,status) VALUES($1,$2,$3,$4,'web','Title','Body','PENDING')")
                .bind(0,historyId).bind(1,tenant).bind(2,id).bind(3,item.getRecipientId()).then().block();
        var attempts=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(inv->attempts.incrementAndGet()==1 ? Mono.error(new IllegalStateException("Transient write failure")) : inv.callRealMethod())
                .when(history).updateStatusByTenantIdAndQueueId(eq(tenant),eq(id),eq("SENT"),eq("IN_APP"),isNull());
        StepVerifier.create(queueService.processItem(item)).expectError(IllegalStateException.class).verify();
        assertThat(db.sql("SELECT status FROM notification_queue WHERE id=$1 AND tenant_id=$2")
                .bind(0,id).bind(1,tenant).map(row->row.get(0,String.class)).one().block()).isEqualTo("PENDING");
        StepVerifier.create(queueService.processItem(item)).verifyComplete();
        StepVerifier.create(queueService.processItem(item)).verifyComplete();
        assertThat(db.sql("SELECT count(*) FROM notification_queue WHERE id=$1 AND tenant_id=$2 AND status='SENT'")
                .bind(0,id).bind(1,tenant).map(row->row.get(0,Long.class)).one().block()).isEqualTo(1);
        assertThat(db.sql("SELECT count(*) FROM notification_history WHERE queue_id=$1 AND tenant_id=$2 AND status='SENT'")
                .bind(0,id).bind(1,tenant).map(row->row.get(0,Long.class)).one().block()).isEqualTo(1);
    }
    @Test void concurrentQueueWorkersConfirmOnceAndCannotDowngradeASentItem() {
        UUID tenant = UUID.randomUUID();
        var item = new NotificationQueue(UUID.randomUUID(), "web", "general", "normal", "Title", "Body");
        item.setTenantId(tenant);
        var saved = queue.save(item).block();
        db.sql("INSERT INTO notification_history(tenant_id,queue_id,recipient_id,channel,title,body,status) VALUES($1,$2,$3,'web','Title','Body','PENDING')")
                .bind(0,tenant).bind(1,saved.getId()).bind(2,saved.getRecipientId()).then().block();
        Flux.range(0,12).flatMap(index -> queueService.processItem(saved),12).then().block();
        verify(history, times(1)).updateStatusByTenantIdAndQueueId(tenant,saved.getId(),"SENT","IN_APP",null);
        saved.restoreProgress("PENDING", saved.getRetryCount(), saved.getMaxRetries(), saved.getLastError(), saved.getNextRetryAt());
        StepVerifier.create(queue.save(saved)).expectError(IllegalStateException.class).verify();
        assertThat(db.sql("SELECT status FROM notification_queue WHERE id=$1 AND tenant_id=$2")
                .bind(0,saved.getId()).bind(1,tenant).map(row -> row.get(0,String.class)).one().block()).isEqualTo("SENT");
    }

    @Test void mobileResourceReadsAndSessionDeactivationRequireTheOwnerInSql() {
        UUID owner = UUID.randomUUID(), foreignOwner = UUID.randomUUID(), device = UUID.randomUUID(), session = UUID.randomUUID();
        String installation = UUID.randomUUID().toString();
        db.sql("INSERT INTO mobile_devices(id,user_id,device_name,device_id,platform) VALUES($1,$2,'Phone',$3,'android')")
                .bind(0,device).bind(1,owner).bind(2,installation).then().block();
        StepVerifier.create(mobileDevices.findByDeviceIdAndUserId(installation, foreignOwner)).verifyComplete();
        assertThat(mobileDevices.existsByDeviceId(installation).block()).isTrue();
        db.sql("INSERT INTO mobile_sessions(id,user_id,device_id,refresh_token,expires_at) VALUES($1,$2,$3,$4,NOW()+INTERVAL '1 day')")
                .bind(0,session).bind(1,owner).bind(2,device).bind(3,UUID.randomUUID().toString()).then().block();
        StepVerifier.create(mobileDevices.findByIdAndUserId(device, foreignOwner)).verifyComplete();
        StepVerifier.create(mobileSessions.findByIdAndUserId(session, foreignOwner)).verifyComplete();
        mobileSessions.deactivateByDeviceIdAndUserId(device, foreignOwner).block();
        assertThat(mobileSessions.findByIdAndUserId(session,owner).block().isActive()).isTrue();
        assertThat(mobileDevices.findByIdAndUserId(device,owner).block().getUserId()).isEqualTo(owner);
        mobileSessions.deactivateByDeviceIdAndUserId(device, owner).block();
        assertThat(mobileSessions.findByIdAndUserId(session,owner).block().isActive()).isFalse();
    }

    @Test void pendingAccessKeyIsGlobalAcrossUsersAndReleasedWhenTheRequestCloses() {
        String installation = UUID.randomUUID().toString();
        String insert = "INSERT INTO mobile_access_requests(user_id,dni,phone_number,status,device_id,expires_at) VALUES($1,'12345678','900000001','PENDING',$2,NOW()+INTERVAL '5 minutes')";
        db.sql(insert).bind(0,UUID.randomUUID()).bind(1,installation).then().block();
        StepVerifier.create(db.sql(insert).bind(0,UUID.randomUUID()).bind(1,installation).then())
                .expectErrorSatisfies(error -> assertThat(error).hasStackTraceContaining("uq_mobile_access_requests_pending_device")).verify();
        db.sql("UPDATE mobile_access_requests SET status='EXPIRED' WHERE device_id=$1").bind(0,installation).then().block();
        db.sql(insert).bind(0,UUID.randomUUID()).bind(1,installation).then().block();
    }

}
