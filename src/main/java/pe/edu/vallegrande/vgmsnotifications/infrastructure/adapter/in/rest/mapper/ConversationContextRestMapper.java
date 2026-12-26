package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentAcademicContext;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.*;

@Component
public class ConversationContextRestMapper {
    public InstitutionContextResponse toResponse(InstitutionProfile value) {
        return new InstitutionContextResponse(value.id(), value.code(), value.name(), value.logoUrl(), value.address(),
                value.country(), value.state(), value.province(), value.district(), value.active());
    }
    public ConversationContextResponse toResponse(ConversationContextResult value) {
        return new ConversationContextResponse(value.conversationId(), toResponse(value.institution()),
                value.participants().stream().map(person -> new ConversationParticipantResponse(person.id(), person.firstName(),
                        person.lastName(), person.fullName(), person.role(), person.gender(), person.active(),
                        person.children().stream().map(child -> new ConversationChildResponse(child.id(), child.fullName(),
                                child.gender(), child.kinshipType(), child.primary(), toResponse(child.academic()))).toList())).toList());
    }

    private StudentAcademicContextResponse toResponse(StudentAcademicContext value) {
        return value == null ? null : new StudentAcademicContextResponse(value.status(), value.academicYearId(),
                value.academicYearName(), value.gradeId(), value.gradeName(), value.sectionId(), value.sectionName());
    }
}
