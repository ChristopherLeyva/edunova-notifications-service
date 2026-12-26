package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto;

public record VerifyParentRequest(@com.fasterxml.jackson.annotation.JsonProperty("dni") String nationalId, String phone) {
}
