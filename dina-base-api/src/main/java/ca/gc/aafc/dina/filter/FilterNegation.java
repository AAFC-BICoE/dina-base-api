package ca.gc.aafc.dina.filter;

/**
 * Negates a {@link FilterComponent}. Used by the operators that have no negated
 * {@link com.querydsl.core.types.Ops} equivalent, NOT_LIKE and NOT_ILIKE.
 *
 * @param component the component to negate
 */
public record FilterNegation(FilterComponent component) implements FilterComponent { }
