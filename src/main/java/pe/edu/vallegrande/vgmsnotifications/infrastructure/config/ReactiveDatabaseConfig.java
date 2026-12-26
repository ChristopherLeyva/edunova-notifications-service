package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import io.r2dbc.spi.ConnectionFactory;
import io.r2dbc.spi.Option;
import org.springframework.boot.autoconfigure.r2dbc.ConnectionFactoryOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.transaction.ReactiveTransactionManager;

@Configuration
public class ReactiveDatabaseConfig {

    @Bean
    public ConnectionFactoryOptionsBuilderCustomizer disablePreparedStatementCache() {
        return builder -> builder.option(Option.valueOf("preparedStatementCacheQueries"), 0)
                .option(Option.valueOf("timeZone"),
                        java.util.TimeZone.getTimeZone(BUSINESS_ZONE));
    }

    @Bean
    public ReactiveTransactionManager transactionManager(ConnectionFactory connectionFactory) {
        return new R2dbcTransactionManager(connectionFactory);
    }
    /** Legacy LocalDateTime contracts always represent America/Lima wall time. */
    @Bean
    public org.springframework.data.r2dbc.convert.R2dbcCustomConversions temporalConversions() {
        return org.springframework.data.r2dbc.convert.R2dbcCustomConversions.of(
                org.springframework.data.r2dbc.dialect.PostgresDialect.INSTANCE,
                LimaTimeReader.INSTANCE, LimaTimeWriter.INSTANCE);
    }

    @org.springframework.data.convert.ReadingConverter
    enum LimaTimeReader implements org.springframework.core.convert.converter.Converter<java.time.OffsetDateTime, java.time.LocalDateTime> {
        INSTANCE;
        public java.time.LocalDateTime convert(java.time.OffsetDateTime source) {
            return source.atZoneSameInstant(BUSINESS_ZONE).toLocalDateTime();
        }
    }

    @org.springframework.data.convert.WritingConverter
    enum LimaTimeWriter implements org.springframework.core.convert.converter.Converter<java.time.LocalDateTime, java.time.OffsetDateTime> {
        INSTANCE;
        public java.time.OffsetDateTime convert(java.time.LocalDateTime source) {
            return source.atZone(BUSINESS_ZONE).toOffsetDateTime();
        }
    }

}
