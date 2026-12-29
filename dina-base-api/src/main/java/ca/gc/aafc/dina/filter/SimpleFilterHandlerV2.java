package ca.gc.aafc.dina.filter;

import ca.gc.aafc.dina.exception.UnknownAttributeException;
import ca.gc.aafc.dina.jpa.JsonbKeyValuePredicate;
import tools.jackson.core.JacksonException;
import com.querydsl.core.types.Ops;

import java.lang.reflect.AccessibleObject;
import java.util.Set;
import lombok.NonNull;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.Metamodel;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.function.BiFunction;
import lombok.extern.log4j.Log4j2;

/**
 * Simple filter handler for filtering by a value in a single attribute.
 * 
 * This handler has been redesigned to use the new Filter Components.
 * 
 * Example GET request where pcrPrimer's:
 * [name] == '101F' : http://localhost:8080/api/pcrPrimer?filter[name]=101F
 */
@Log4j2
public final class SimpleFilterHandlerV2 {

  private SimpleFilterHandlerV2() {
  }

  /**
   * Generates a predicate for a given filter component.
   *
   * @param cb        The criteria builder, cannot be null
   * @param root      The root type, cannot be null
   * @param parser    Lambda Expression to convert a given string value to a
   *                  given class representation of that value
   * @param metamodel JPA Metamodel
   * @return Generates a predicate for a given filter component.
   */
  public static Predicate createPredicate(
    @NonNull Root<?> root,
    @NonNull CriteriaBuilder cb,
    @NonNull BiFunction<String, Class<?>, Object> parser,
    @NonNull Metamodel metamodel,
    FilterComponent fc) {
    return createPredicate(new PredicateContext(cb, parser, metamodel), root, fc);
  }

  /**
   * Main function to create {@link Predicate} from {@link FilterComponent}.
   * @param fc
   * @return the {@link Predicate} or null if the provided {@link FilterComponent} was null
   */
  private static Predicate createPredicate(
    @NonNull PredicateContext ctx,
    @NonNull Root<?> root,
    FilterComponent fc) {

    if (fc == null) {
      return null;
    }

    Predicate predicate;
    switch (fc) {
      case FilterGroup fgrp ->
        predicate = handleConjunction(ctx, root, fgrp.getConjunction(), fgrp.getComponents());
      case FilterNegation negation -> predicate = handleNegation(ctx, root, negation);
      case FilterExpression fEx -> predicate = buildPredicate(ctx, root, fEx);
      default -> throw new IllegalStateException("Unexpected value: " + fc);
    }
    return predicate;
  }

  /**
   * Build a predicate from a {@link FilterExpression}.
   * @param filterExpression  The Filter Expression to generate the predicate from.
   * @return the predicate
   */
  private static Predicate buildPredicate(PredicateContext ctx, Root<?> root, FilterExpression filterExpression) {
    Object filterValue = filterExpression.value();

    // Using the attribute path on the component, generate a list of all the path steps.
    // "data.attributes.name" --> ["data", "attributes", "name"]
    List<String> attributePath = Arrays.asList(
      StringUtils.split(filterExpression.attribute(), '.')
    );

    Path<?> path = root;
    boolean attributeFound = false;
    Optional<Attribute<?, ?>> attribute = Optional.empty();
    for (int i = 0; i < attributePath.size(); i++) {
      String pathElement = attributePath.get(i);
      attribute = findAttribute(
        ctx.metamodel(), List.of(pathElement), path.getJavaType());

      if (attribute.isPresent()) {
        boolean isLastElement = i == attributePath.size() - 1;
        if (!isLastElement && isToOneRelationship(attribute.get()) && path instanceof From<?, ?> from) {
          // path.get would exclude the entities without the relationship from the whole query, even if they
          // match a null comparison or another condition of an OR
          path = leftJoin(from, pathElement);
        } else {
          path = path.get(pathElement);
        }
        if (isBasicAttribute(attribute.get())) {
          attributeFound = true;
          break;
        }
      }
    }

    // A relationship can only be compared with null
    if (!attributeFound && !(filterExpression.isNullComparison()
      && attribute.isPresent() && isToOneRelationship(attribute.get()))) {
      throw new UnknownAttributeException(filterExpression.attribute());
    }

    // A jsonb attribute is excluded since the value is compared with a key inside the document
    if (filterValue == null || filterExpression.isNullComparison() && !isJsonb(attribute.get())) {
      return generateNullComparisonPredicate(ctx.cb(),
        path, filterExpression.operator());
    } else  if (isJsonb(attribute.get())) {
      try {
        return generateJsonbPredicate(ctx,
            path.getParentPath(), attributePath, attribute.get().getName(), filterValue.toString());
      } catch (JacksonException e) {
        throw new IllegalArgumentException("Invalid Json filter value", e);
      }
    } else {
      return generatePredicate(ctx, path, filterExpression.operator(),
        filterValue.toString());
    }
  }

  private static Predicate generatePredicate(PredicateContext ctx, Path<?> path, Ops operator, String value) {
    return switch (operator) {
      case NE -> ctx.cb().not(ctx.cb().equal(path, ctx.parser().apply(value, path.getJavaType())));
      case EQ -> ctx.cb().equal(path, ctx.parser().apply(value, path.getJavaType()));
      case LIKE -> generateLikePredicate(ctx.cb(), (Path<String>) path, LikePattern.of(value));
      // there is no built-in support for case-insensitive like in Hibernate so, we are using
      // lower case. Could have performance impact on very large tables
      case LIKE_IC -> generateLikePredicate(ctx.cb(), ctx.cb().lower((Path<String>) path),
        LikePattern.of(value.toLowerCase()));
      case IN -> generateInPredicate(ctx, path, value);
      case LT, LOE, GT, GOE -> generateComparablePredicate(ctx.cb(), path, operator, ctx.parser().apply(value, path.getJavaType()));
      default -> {
        log.warn("Unhandled operator: {}", operator);
        yield null;
      }
    };
  }

  private static Predicate generateLikePredicate(CriteriaBuilder cb, Expression<String> expression,
                                                 LikePattern pattern) {
    return pattern.escaped() ? cb.like(expression, pattern.text(), LikePattern.ESCAPE_CHARACTER) :
      cb.like(expression, pattern.text());
  }

  /**
   * Generates an IN predicate for the provided Path and values (comma separated, quotes to escape comma)
   * @param path
   * @param values comma-separated
   * @return
   */
  private static Predicate generateInPredicate(PredicateContext ctx, Path<?> path, String values) {
    if (values == null || values.trim().isEmpty()) {
      return null;
    }
    Set<String> valueSet = QueryStringParser.parseQuotedValues(values);
    List<Object> parsedValues =
      valueSet.stream().map(v -> ctx.parser().apply(v, path.getJavaType())).toList();

    return path.in(parsedValues);
  }

  /**
   * Generates a predicate for null comparison based on the provided operator.
   *
   * @param cb         the CriteriaBuilder used to construct the predicate
   * @param basicPath  the basic path to be compared for null
   * @param operator   the operator indicating the type of null comparison
   * @return the generated Predicate for null comparison
   */
  private static Predicate generateNullComparisonPredicate(
      @NonNull CriteriaBuilder cb, @NonNull Path<?> basicPath, @NonNull Ops operator) {
    return switch (operator.toString()) {
      case "NE" -> cb.isNotNull(basicPath);
      case "EQ", "LIKE" -> cb.isNull(basicPath);
      default -> cb.and();
    };
  }

  /**
   * Generates a JSONB predicate for querying a path based on the provided attribute path, 
   * column name, and value.
   *
   * @param ctx            Context for building the predicate
   * @param attributePath  the list of attribute paths to traverse within the JSONB structure.
   * @param columnName     the name of the column to match within the JSONB structure.
   * @param value          the value to match against the specified column name.
   * @return a Predicate representing the generated JSONB predicate.
   * @throws JacksonException if an error occurs during JSON processing.
   */
  private static <E> Predicate generateJsonbPredicate(
    PredicateContext ctx,
    Path<E> root, List<String> attributePath, String columnName, String value
  ) throws JacksonException {
    Queue<String> jsonbPath = new LinkedList<>(attributePath);
    while (!jsonbPath.isEmpty()) {
      if (jsonbPath.poll().equalsIgnoreCase(columnName)) {
        return JsonbKeyValuePredicate.onKey(columnName, StringUtils.join(jsonbPath, "."))
          .buildUsing(root, ctx.cb(), value, true);
      }
    }
    return null;
  }

  /**
   * Generates a predicate for the given attribute and value for operators LT, LOE, GT, GOE
   *
   * @param criteriaBuilder The CriteriaBuilder instance
   * @param path The path to the entity attribute
   * @param operator the operator
   * @param value The value to compare (as Object)
   * @return Predicate representing the operation
   * @throws IllegalArgumentException if the value type or operator is not comparable
   */
  public static Predicate generateComparablePredicate(CriteriaBuilder criteriaBuilder,
                                   Path<?> path, Ops operator, Object value) {

    if (value == null) {
      throw new IllegalArgumentException("Value cannot be null");
    }

    if (!(value instanceof Comparable)) {
      throw new IllegalArgumentException(
        "Value must implement Comparable. Type: " + value.getClass().getName()
      );
    }

    @SuppressWarnings("unchecked")
    Path<Comparable<Object>> comparablePath = (Path<Comparable<Object>>) path;

    @SuppressWarnings("unchecked")
    Comparable<Object> comparableValue = (Comparable<Object>) value;

    return switch (operator) {
      case LT -> criteriaBuilder.lessThan(comparablePath, comparableValue);
      case LOE -> criteriaBuilder.lessThanOrEqualTo(comparablePath, comparableValue);
      case GT -> criteriaBuilder.greaterThan(comparablePath, comparableValue);
      case GOE ->  criteriaBuilder.greaterThanOrEqualTo(comparablePath, comparableValue);
      default -> throw new IllegalArgumentException("Not a supported operator: " + operator);
    };
  }

  /**
   * Returns the attribute registered with the given meta-model found at the given
   * attribute path.
   *
   * @param metamodel     - JPA Metamodel
   * @param attributePath - list of attribute names represented by the requested
   *                      path
   * @param rootType      - Initial Owning Java class of the attribute to search
   * @return Returns the attribute found and the given attribute path.
   */
  private static <E> Optional<Attribute<?, ?>> findAttribute(
      @NonNull Metamodel metamodel,
      @NonNull List<String> attributePath,
      @NonNull Class<? extends E> rootType) {
    if (CollectionUtils.isEmpty(attributePath)) {
      return Optional.empty();
    }

    Class<?> rootJavaType = rootType;
    Attribute<?, ?> attribute = null;
    try {
      for (String pathField : attributePath) {
        attribute = metamodel.entity(rootJavaType).getAttributes()
          .stream()
          .filter(a -> a.getName().equalsIgnoreCase(pathField))
          .findFirst().orElse(null);
        if (attribute == null || isBasicAttribute(attribute)) {
          return Optional.ofNullable(attribute);
        } else {
          rootJavaType = attribute.getJavaType();
        }
      }
    } catch (IllegalArgumentException ex) {
      return Optional.empty();
    }

    return Optional.ofNullable(attribute);
  }

  /**
   * Returns true if the given attribute is basic. A basic attribute's value can
   * map directly to the column
   * value in the database.
   *
   * @param attribute attribute to evaluate
   * @return true if the given attribute is basic.
   */
  private static boolean isBasicAttribute(@NonNull Attribute<?, ?> attribute) {
    return Attribute.PersistentAttributeType.BASIC.equals(attribute.getPersistentAttributeType());
  }

  /**
   * Left joins a relationship to a single entity, or returns the left join if there is already one.
   */
  private static From<?, ?> leftJoin(From<?, ?> from, String relationship) {
    for (Join<?, ?> join : from.getJoins()) {
      if (join.getJoinType() == JoinType.LEFT && relationship.equals(join.getAttribute().getName())) {
        return join;
      }
    }
    return from.join(relationship, JoinType.LEFT);
  }

  /**
   * Returns true if the given attribute is a relationship to a single entity.
   */
  private static boolean isToOneRelationship(@NonNull Attribute<?, ?> attribute) {
    return attribute.isAssociation() && !attribute.isCollection();
  }

  /**
   * Check if the attribute contains a JSONB type annotation on either the field
   * or the method.
   * 
   * The getJavaMember() reflects the identifying information about a single
   * member (a field or a method) where is where the annotation is stored.
   * 
   * The getJavaMember().getName() will return the method or field name.
   */
  private static boolean isJsonb(@NonNull Attribute<?, ?> attribute) {
    Class<?> clazz = attribute.getJavaMember().getDeclaringClass();

    // Check field for annotation.
    AccessibleObject ao = safeGetDeclaredField(clazz, attribute.getName());
    if (isJdbcTypeCodeJson(ao)) {
      return true;
    }

    // If no annotation is present on the field, check the method instead.
    ao = safeGetDeclaredMethod(clazz, attribute.getJavaMember().getName());
    if (isJdbcTypeCodeJson(ao)) {
      return true;
    }

    // Could not find the annotation, not detected as jsonb.
    return false;
  }

  private static boolean isJdbcTypeCodeJson(AccessibleObject ao) {
    return ao != null && ao.isAnnotationPresent(JdbcTypeCode.class) &&
      ao.getAnnotation(JdbcTypeCode.class).value() == SqlTypes.JSON;
  }

  private static Predicate handleConjunction(PredicateContext ctx, Root<?> root,
                                             FilterGroup.Conjunction conjunction, List<FilterComponent> conjunctionList) {

    if (CollectionUtils.isEmpty(conjunctionList)) {
      return null;
    }

    List<Predicate> predicates = new ArrayList<>();
    for (FilterComponent fc : conjunctionList) {
      Predicate predicate = switch(fc) {
        case FilterGroup fg -> createPredicate(ctx, root, fg);
        case FilterNegation negation -> handleNegation(ctx, root, negation);
        case FilterExpression fex -> buildPredicate(ctx, root, fex);
        default -> throw new IllegalStateException("Unexpected value: " + fc);
      };

      if (predicate != null) {
        predicates.add(predicate);
      }
    }

    if (!predicates.isEmpty()) {
      return switch (conjunction) {
        case OR -> ctx.cb().or(predicates.toArray(Predicate[]::new));
        case AND -> ctx.cb().and(predicates.toArray(Predicate[]::new));
      };
    }
    return null;
  }

  /**
   * Negates the predicate of a component. As in SQL, a null attribute doesn't match the negation.
   */
  private static Predicate handleNegation(PredicateContext ctx, Root<?> root, FilterNegation negation) {
    Predicate predicate = createPredicate(ctx, root, negation.component());
    return predicate == null ? null : ctx.cb().not(predicate);
  }

  private static Field safeGetDeclaredField(Class<?> clazz, String attributeName) {
    try {
      return clazz.getDeclaredField(attributeName);
    } catch (NoSuchFieldException e) {
      // ignore
    }
    return null;
  }

  private static Method safeGetDeclaredMethod(Class<?> clazz, String methodName) {
    try {
      return clazz.getDeclaredMethod(methodName);
    } catch (NoSuchMethodException e) {
      // ignore
    }
    return null;
  }

  public record PredicateContext(CriteriaBuilder cb, BiFunction<String, Class<?>, Object> parser,
                                 Metamodel metamodel) {
  }

}
