package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.util.List;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationParticipant;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;

public record ConversationContextResult(UUID conversationId, InstitutionProfile institution,
        List<ConversationParticipant> participants) { }
