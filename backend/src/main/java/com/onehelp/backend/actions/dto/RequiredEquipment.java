package com.onehelp.backend.actions.dto;

import java.util.List;

/** Both request and response shape — a list of free-text items per locale, may be
 * empty (never null; normalized to an empty list server-side if omitted). */
public record RequiredEquipment(List<String> el, List<String> en) {}
