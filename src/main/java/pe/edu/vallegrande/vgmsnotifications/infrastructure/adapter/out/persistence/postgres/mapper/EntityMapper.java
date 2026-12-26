package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.DEFAULT_PRIORITY;

/**
 * Traduce entre los modelos de dominio y las entidades de persistencia.
 * Los modelos de dominio no llevan anotaciones de Spring Data; las entidades de
 * este paquete son las unicas que se mapean contra las tablas de PostgreSQL.
 */
public final class EntityMapper {

    private EntityMapper() {
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess toDomain(
            pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileAccessRequestEntity entity) {
        var domain = new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess();
        domain.setId(entity.getId());
        domain.setUserId(entity.getUserId());
        domain.setNationalId(entity.getNationalId());
        domain.setPhoneNumber(entity.getPhoneNumber());
        domain.setFirstName(entity.getFirstName());
        domain.setLastName(entity.getLastName());
        domain.setStatus(entity.getStatus());
        domain.setDeviceId(entity.getDeviceId());
        domain.setDeviceName(entity.getDeviceName());
        domain.setPlatform(entity.getPlatform());
        domain.setCreatedAt(entity.getCreatedAt());
        domain.setExpiresAt(entity.getExpiresAt());
        domain.setDecidedAt(entity.getDecidedAt());
        domain.setDecidedBy(entity.getDecidedBy());
        domain.setInstitutionId(entity.getInstitutionId());
        domain.setNew(false);
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileAccessRequestEntity toEntity(
            pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileAccessRequestEntity();
        entity.setId(domain.getId());
        entity.setNew(domain.isNew());
        entity.setUserId(domain.getUserId());
        entity.setNationalId(domain.getNationalId());
        entity.setPhoneNumber(domain.getPhoneNumber());
        entity.setFirstName(domain.getFirstName());
        entity.setLastName(domain.getLastName());
        entity.setStatus(domain.getStatus());
        entity.setDeviceId(domain.getDeviceId());
        entity.setDeviceName(domain.getDeviceName());
        entity.setPlatform(domain.getPlatform());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setExpiresAt(domain.getExpiresAt());
        entity.setDecidedAt(domain.getDecidedAt());
        entity.setDecidedBy(domain.getDecidedBy());
        entity.setInstitutionId(domain.getInstitutionId());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice toDomain(
            pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileDeviceEntity entity) {
        var domain = new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice();
        domain.setId(entity.getId());
        domain.setUserId(entity.getUserId());
        domain.setDeviceName(entity.getDeviceName());
        domain.setDeviceId(entity.getDeviceId());
        domain.setPlatform(entity.getPlatform());
        domain.setPushToken(entity.getPushToken());
        domain.setIpAddress(entity.getIpAddress());
        domain.setTrusted(entity.isTrusted());
        domain.setFirstSeenAt(entity.getFirstSeenAt());
        domain.setLastSeenAt(entity.getLastSeenAt());
        domain.setCreatedAt(entity.getCreatedAt());
        domain.setNew(false);
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileDeviceEntity toEntity(
            pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileDeviceEntity();
        entity.setId(domain.getId());
        entity.setNew(domain.isNew());
        entity.setUserId(domain.getUserId());
        entity.setDeviceName(domain.getDeviceName());
        entity.setDeviceId(domain.getDeviceId());
        entity.setPlatform(domain.getPlatform());
        entity.setPushToken(domain.getPushToken());
        entity.setIpAddress(domain.getIpAddress());
        entity.setTrusted(domain.isTrusted());
        entity.setFirstSeenAt(domain.getFirstSeenAt());
        entity.setLastSeenAt(domain.getLastSeenAt());
        entity.setCreatedAt(domain.getCreatedAt());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession toDomain(
            pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileSessionEntity entity) {
        var domain = new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession();
        domain.setId(entity.getId());
        domain.setUserId(entity.getUserId());
        domain.setDeviceId(entity.getDeviceId());
        domain.setRefreshToken(entity.getRefreshToken());
        domain.setIpAddress(entity.getIpAddress());
        domain.setUserAgent(entity.getUserAgent());
        domain.setActive(entity.isActive());
        domain.setLastActivityAt(entity.getLastActivityAt());
        domain.setExpiresAt(entity.getExpiresAt());
        domain.setCreatedAt(entity.getCreatedAt());
        domain.setClosedAt(entity.getClosedAt());
        domain.setNew(false);
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileSessionEntity toEntity(
            pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileSessionEntity();
        entity.setId(domain.getId());
        entity.setNew(domain.isNew());
        entity.setUserId(domain.getUserId());
        entity.setDeviceId(domain.getDeviceId());
        entity.setRefreshToken(domain.getRefreshToken());
        entity.setIpAddress(domain.getIpAddress());
        entity.setUserAgent(domain.getUserAgent());
        entity.setActive(domain.isActive());
        entity.setLastActivityAt(domain.getLastActivityAt());
        entity.setExpiresAt(domain.getExpiresAt());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setClosedAt(domain.getClosedAt());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox toDomain(
            pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationInboxEntity entity) {
        var domain = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox.restore(entity.getId(),
                entity.getRecipientUserId(), entity.getIsRead(), entity.getReadAt(),
                entity.getIsAcknowledged(), entity.getAcknowledgedAt());
        domain.setSenderUserId(entity.getSenderUserId());
        domain.setStudentId(entity.getStudentId());
        domain.setNotificationType(entity.getNotificationType());
        domain.setConversationId(entity.getConversationId());
        domain.setTitle(entity.getTitle());
        domain.setBody(entity.getBody());
        domain.setChannel(entity.getChannel());
        domain.setIdempotencyKey(entity.getIdempotencyKey());
        domain.setCategory(entity.getCategory());
        domain.setSubCategory(entity.getSubCategory());
        domain.setMetadata(entity.getMetadata());
        domain.setType(entity.getType());
        domain.setPriority(entity.getPriority());
        domain.setScheduledAt(entity.getScheduledAt());
        domain.setSummary(entity.getSummary());
        domain.setTenantId(entity.getTenantId());
        domain.setCreatedAt(entity.getCreatedAt());
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationInboxEntity toEntity(
            pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationInboxEntity();
        entity.setId(domain.getId());
        entity.setRecipientUserId(domain.getRecipientUserId());
        entity.setSenderUserId(domain.getSenderUserId());
        entity.setStudentId(domain.getStudentId());
        entity.setNotificationType(domain.getNotificationType());
        entity.setConversationId(domain.getConversationId());
        entity.setTitle(domain.getTitle());
        entity.setBody(domain.getBody());
        entity.setChannel(domain.getChannel());
        entity.setIdempotencyKey(domain.getIdempotencyKey());
        entity.setCategory(domain.getCategory());
        entity.setSubCategory(domain.getSubCategory());
        entity.setIsRead(domain.getIsRead());
        entity.setReadAt(domain.getReadAt());
        entity.setMetadata(domain.getMetadata());
        entity.setType(domain.getType() == null ? "message" : domain.getType());
        entity.setPriority(domain.getPriority() == null ? DEFAULT_PRIORITY : domain.getPriority());
        entity.setIsAcknowledged(Boolean.TRUE.equals(domain.getIsAcknowledged()));
        entity.setAcknowledgedAt(domain.getAcknowledgedAt());
        entity.setScheduledAt(domain.getScheduledAt());
        entity.setSummary(domain.getSummary());
        entity.setTenantId(domain.getTenantId());
        entity.setCreatedAt(domain.getCreatedAt());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage toDomain(pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.BroadcastMessageEntity entity) {
        var domain = pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage.create(
                entity.getSenderUserId(), entity.getSenderRole(), entity.getSegmentType(),
                entity.getNotificationType(), entity.getRecipientCount(), entity.getTenantId(), entity.getSentAt());
        domain.setId(entity.getId());
        domain.setSenderUserId(entity.getSenderUserId());
        domain.setIdempotencyKey(entity.getIdempotencyKey());
        domain.setSenderRole(entity.getSenderRole());
        domain.setSegmentType(entity.getSegmentType());
        domain.setGradeId(entity.getGradeId());
        domain.setSectionId(entity.getSectionId());
        domain.setNotificationType(entity.getNotificationType());
        domain.setRecipientCount(entity.getRecipientCount());
        domain.restoreDelivery(entity.getStatus(), entity.getSentAt());
        domain.setTenantId(entity.getTenantId());
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.BroadcastMessageEntity toEntity(pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.BroadcastMessageEntity();
        entity.setId(domain.getId());
        entity.setSenderUserId(domain.getSenderUserId());
        entity.setIdempotencyKey(domain.getIdempotencyKey());
        entity.setSenderRole(domain.getSenderRole());
        entity.setSegmentType(domain.getSegmentType());
        entity.setGradeId(domain.getGradeId());
        entity.setSectionId(domain.getSectionId());
        entity.setNotificationType(domain.getNotificationType());
        entity.setRecipientCount(domain.getRecipientCount());
        entity.setStatus(domain.getStatus());
        entity.setTenantId(domain.getTenantId());
        entity.setSentAt(domain.getSentAt());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory toDomain(pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationHistoryEntity entity) {
        var domain = new pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory();
        domain.setId(entity.getId());
        domain.setQueueId(entity.getQueueId());
        domain.setRecipientId(entity.getRecipientId());
        domain.setSenderUserId(entity.getSenderUserId());
        domain.setChannel(entity.getChannel());
        domain.setNotificationType(entity.getNotificationType());
        domain.setTitle(entity.getTitle());
        domain.setBody(entity.getBody());
        domain.restoreDelivery(entity.getStatus(), entity.getChannelStatus(), entity.getErrorMessage(), entity.getSentAt());
        domain.setTenantId(entity.getTenantId());
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationHistoryEntity toEntity(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationHistoryEntity();
        entity.setId(domain.getId());
        entity.setQueueId(domain.getQueueId());
        entity.setRecipientId(domain.getRecipientId());
        entity.setSenderUserId(domain.getSenderUserId());
        entity.setChannel(domain.getChannel());
        entity.setNotificationType(domain.getNotificationType());
        entity.setTitle(domain.getTitle());
        entity.setBody(domain.getBody());
        entity.setStatus(domain.getStatus());
        entity.setChannelStatus(domain.getChannelStatus());
        entity.setErrorMessage(domain.getErrorMessage());
        entity.setSentAt(domain.getSentAt());
        entity.setTenantId(domain.getTenantId());
        return entity;
    }

    public static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue toDomain(pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationQueueEntity entity) {
        var domain = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue.restore(entity.getId(),
                entity.getRecipientId(), entity.getChannel(), entity.getNotificationType());
        domain.setPriority(entity.getPriority());
        domain.restoreProgress(entity.getStatus(), entity.getRetryCount(), entity.getMaxRetries(),
                entity.getLastError(), entity.getNextRetryAt());
        domain.setRenderedTitle(entity.getRenderedTitle());
        domain.setRenderedBody(entity.getRenderedBody());
        domain.setTenantId(entity.getTenantId());
        domain.setCreatedAt(entity.getCreatedAt());
        domain.setUpdatedAt(entity.getUpdatedAt());
        return domain;
    }

    public static pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationQueueEntity toEntity(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue domain) {
        var entity = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.NotificationQueueEntity();
        entity.setId(domain.getId());
        entity.setRecipientId(domain.getRecipientId());
        entity.setChannel(domain.getChannel());
        entity.setNotificationType(domain.getNotificationType());
        entity.setPriority(domain.getPriority() == null ? DEFAULT_PRIORITY : domain.getPriority());
        entity.setStatus(domain.getStatus());
        entity.setRetryCount(domain.getRetryCount());
        entity.setMaxRetries(domain.getMaxRetries());
        entity.setRenderedTitle(domain.getRenderedTitle());
        entity.setRenderedBody(domain.getRenderedBody());
        entity.setLastError(domain.getLastError());
        entity.setNextRetryAt(domain.getNextRetryAt());
        entity.setTenantId(domain.getTenantId());
        entity.setCreatedAt(domain.getCreatedAt());
        entity.setUpdatedAt(domain.getUpdatedAt());
        return entity;
    }

}
