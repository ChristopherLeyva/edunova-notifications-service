package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto;

public record UserApiResponse<T>(boolean success, T data, String message) { }
