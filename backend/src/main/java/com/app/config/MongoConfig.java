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
