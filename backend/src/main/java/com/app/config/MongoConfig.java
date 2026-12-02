package com.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions.BigDecimalRepresentation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

/**
 * Configuração do MongoDB.
 * <ul>
 *   <li>Habilita {@code @Transactional} sobre o MongoDB (exige replica set).</li>
 *   <li>Grava {@link BigDecimal} como Decimal128 (o padrão do Spring Data é String),
 *   permitindo somas e comparações numéricas nas agregações sem perder precisão.</li>
 *   <li>Grava {@link LocalDate} como meia-noite UTC (o padrão usaria o fuso da máquina),
 *   para que datas do seed ({@code ISODate("2026-11-30")}) e filtros por período sejam consistentes.</li>
 * </ul>
 */
@Configuration
public class MongoConfig {

    @Bean
    public MongoTransactionManager transactionManager(MongoDatabaseFactory databaseFactory) {
        return new MongoTransactionManager(databaseFactory);
    }

    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        return MongoCustomConversions.create(config -> config
                .bigDecimal(BigDecimalRepresentation.DECIMAL128)
                .registerConverters(List.of(new LocalDateParaDate(), new DateParaLocalDate())));
    }

    @WritingConverter
    static class LocalDateParaDate implements Converter<LocalDate, Date> {
        @Override
        public Date convert(LocalDate data) {
            return Date.from(data.atStartOfDay(ZoneOffset.UTC).toInstant());
        }
    }

    @ReadingConverter
    static class DateParaLocalDate implements Converter<Date, LocalDate> {
        @Override
        public LocalDate convert(Date data) {
            return data.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
        }
    }
}
