package pe.edu.vallegrande.vgmsnotifications.domain.vo;

/**
 * Ventana acotada de un listado: cuántos elementos devolver ({@code limit}, 1..100)
 * y desde qué posición ({@code offset}, >= 0). Ningún listado devuelve la colección completa.
 */
public record ListWindow(int limit, int offset) {
    public static final int MAX_LIMIT = 100;
    public static final int DEFAULT_LIMIT = 50;
    /** Tamaño de página por defecto de la bandeja y del historial de avisos. */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** Mismo valor como texto, para {@code @RequestParam(defaultValue = ...)}. */
    public static final String DEFAULT_PAGE_SIZE_TEXT = "" + DEFAULT_PAGE_SIZE;
    /** Página máxima aceptada: evita el desbordamiento de {@code page * size}. */
    public static final int MAX_PAGE = 1_000_000;
    /** Lote de eventos pendientes que procesa cada ciclo del planificador. */
    public static final int EVENT_BATCH_SIZE = DEFAULT_LIMIT;

    public ListWindow {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit debe estar entre 1 y " + MAX_LIMIT);
        }
        if (offset < 0) {
            throw new IllegalArgumentException("offset no puede ser negativo");
        }
    }

    /** Ventana por defecto para llamadas internas que no indican paginación. */
    public static ListWindow defaults() {
        return new ListWindow(DEFAULT_LIMIT, 0);
    }

    /** Construye la ventana desde parámetros opcionales de la API. */
    public static ListWindow of(Integer limit, Integer offset, int defaultLimit) {
        return new ListWindow(limit == null ? defaultLimit : limit, offset == null ? 0 : offset);
    }

    public <T> reactor.core.publisher.Flux<T> apply(reactor.core.publisher.Flux<T> items) {
        return items.skip(offset).take(limit);
    }
}
