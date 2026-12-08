package com.livestock.persistence.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Date;

/** Stores legacy java.util.Date values as UTC-aware PostgreSQL timestamptz values. */
@Converter
public class UtcDateTimeConverter implements AttributeConverter<Date, OffsetDateTime> {

    @Override
    public OffsetDateTime convertToDatabaseColumn(Date value) {
        return value == null ? null : value.toInstant().atOffset(ZoneOffset.UTC);
    }

    @Override
    public Date convertToEntityAttribute(OffsetDateTime value) {
        return value == null ? null : Date.from(value.toInstant());
    }
}
