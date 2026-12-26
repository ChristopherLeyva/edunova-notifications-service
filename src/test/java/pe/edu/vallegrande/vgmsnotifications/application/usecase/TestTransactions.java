package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.mockito.Mockito.*;
import reactor.core.publisher.Mono;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.ReactiveTransaction;

final class TestTransactions {
    private TestTransactions() { }
    static ReactiveTransactionManager manager() {
        var manager = mock(ReactiveTransactionManager.class);
        var transaction = mock(ReactiveTransaction.class);
        when(manager.getReactiveTransaction(any())).thenReturn(Mono.just(transaction));
        when(manager.commit(any())).thenReturn(Mono.empty());
        when(manager.rollback(any())).thenReturn(Mono.empty());
        return manager;
    }
}
