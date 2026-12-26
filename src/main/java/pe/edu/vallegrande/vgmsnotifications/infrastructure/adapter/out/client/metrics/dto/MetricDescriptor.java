package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.metrics.dto;

/** Stable instrument metadata used when registering notification meters. */
public record MetricDescriptor(String name, String description) { }
