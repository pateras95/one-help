package com.onehelp.backend.common.persistence;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;

/**
 * Maps a {@code List<String>} to a MySQL {@code JSON} column (e.g.
 * {@code actions.required_equipment_el}/{@code _en}) and back. MySQL 8 has no native
 * array type and this list is never filtered/queried by element — it is only ever
 * read and displayed whole (database-schema.md's "normalize only when actually
 * queried/filtered" rule) — so a plain JSON column plus this converter is simpler than
 * a child table.
 */
@Converter
public class StringListJsonConverter implements AttributeConverter<List<String>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> LIST_OF_STRING = new TypeReference<>() {};

    @Override
    public String convertToDatabaseColumn(List<String> attribute) {
        try {
            return MAPPER.writeValueAsString(attribute == null ? List.of() : attribute);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize string list to JSON", ex);
        }
    }

    @Override
    public List<String> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return List.of();
        }
        try {
            return MAPPER.readValue(dbData, LIST_OF_STRING);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to deserialize JSON string list", ex);
        }
    }
}
