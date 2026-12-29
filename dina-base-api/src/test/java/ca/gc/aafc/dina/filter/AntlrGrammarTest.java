package ca.gc.aafc.dina.filter;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.querydsl.core.types.Ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AntlrGrammarTest {

  @Test
  public void onFilterAsString_structureReturned2() {
    String content =
      "filter[type][EQ]=metadata&filter[name][EQ]=drawing.png&filter[group][EQ]=test";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    queryComponent.getFilterExpression();
  }

  @Test
  public void onFilterWithInvalidIntValue_structureReturned2() {
    String content =
      "filter[name]=aafc&page[limit]=99999999999999999999";

    assertThrows(IllegalArgumentException.class, () -> QueryStringParser.parse(content));
  }

  @Test
  public void onSparseFieldSet_structureReturned() {
    String content =
      "filter[type][EQ]=metadata&filter[name][EQ]=drawing.png&fields[metadata]=name,type";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    List<String> fields = queryComponent.getFields().get("metadata");
    assertTrue(fields.contains("name"));
    assertTrue(fields.contains("type"));
  }

  @Test
  public void onOptionalField_structureReturned() {
    String content =
      "filter[type][EQ]=metadata&filter[name][EQ]=drawing.png&optfields[my-metadata]=md5";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    List<String> optFields = queryComponent.getOptionalFields().get("my-metadata");
    assertTrue(optFields.contains("md5"));
  }

  @Test
  public void onReservedWord_structureReturned() {
    String content =
      "filter[extension.fields.dinaComponent]=filter";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    FilterExpression fEx = queryComponent.getFilterExpression().get();
    assertEquals("extension.fields.dinaComponent", fEx.attribute());
    assertEquals("filter", fEx.value());
  }

  @Test
  public void onFilterAsString_structureReturned() {
    String content =
      "filter[name][EQ]=2&filter[position][NEQ]=manager,supervisor&sort=position,-name&page[offset]=5&page[limit]=1&include=author.name";

    String content2 = "filter[createdBy.name][EQ]=John Doe&filter[createdBy.age][GT]=30&"+
      "filter[updatedBy.name][NEQ]=Jane&filter[position][LT]=5&sort=position,-name&"+
      "page[limit]=10&page[offset]=20&include=author._name,author.age";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    assertNotNull(queryComponent.getFilters());

    assertEquals("position", queryComponent.getSorts().get(0));
    assertEquals("-name", queryComponent.getSorts().get(1));
    assertTrue(queryComponent.getIncludes().contains("author.name"));

    assertEquals(5, queryComponent.getPageOffset());
    assertEquals(1, queryComponent.getPageLimit());

    QueryComponent queryComponent2 = QueryStringParser.parse(content2);

    assertNotNull(queryComponent2.getFilters());

    FilterGroup fg1 = queryComponent2.getFilterGroup().orElseThrow();
    assertEquals("John Doe", ((FilterExpression)fg1.getComponents().getFirst()).value());
    assertEquals("position", queryComponent2.getSorts().get(0));
    assertEquals("-name", queryComponent2.getSorts().get(1));
    assertTrue(queryComponent2.getIncludes().contains("author._name"));
    assertTrue(queryComponent2.getIncludes().contains("author.age"));

    assertEquals(20, queryComponent2.getPageOffset());
    assertEquals(10, queryComponent2.getPageLimit());
  }

  @Test
  public void onNoFilterAsString_structureReturned() {
    String content = "sort=position,-name&page[offset]=5&page[limit]=1&include=author.name";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    assertEquals("position", queryComponent.getSorts().get(0));
    assertEquals("-name", queryComponent.getSorts().get(1));
    assertTrue(queryComponent.getIncludes().contains("author.name"));

    assertEquals(5, queryComponent.getPageOffset());
    assertEquals(1, queryComponent.getPageLimit());
  }

  @Test
  public void onEqWithList_structureReturned() {
    String content = "filter[name][EQ]=e1,e2";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    FilterGroup fg = queryComponent.getFilterGroup().orElseThrow();

    assertEquals(2, fg.getComponents().size());

    // Name expected for both components.
    assertEquals("name", ((FilterExpression)fg.getComponents().getFirst()).attribute());
    assertEquals("name", ((FilterExpression)fg.getComponents().getLast()).attribute());

    // EQ operator expected for both components.
    assertEquals(Ops.EQ, ((FilterExpression)fg.getComponents().getFirst()).operator());
    assertEquals(Ops.EQ, ((FilterExpression)fg.getComponents().getLast()).operator());

    // Values expected for both components.
    assertEquals("e1", ((FilterExpression)fg.getComponents().getFirst()).value());
    assertEquals("e2", ((FilterExpression)fg.getComponents().getLast()).value());
    
    // Conjunction expected to be OR.
    assertEquals(FilterGroup.Conjunction.OR, fg.getConjunction());
  }

  @Test
  public void onNoOperator_EqualOperatorUsed() {
    String content = "filter[type]=metadata&filter[name]=drawing.png&filter[group][EQ]=test";

    QueryComponent queryComponent = QueryStringParser.parse(content);
    FilterGroup fg = queryComponent.getFilterGroup().orElseThrow();

    assertEquals("metadata", ((FilterExpression)fg.getComponents().getFirst()).value());
    assertEquals(Ops.EQ, ((FilterExpression)fg.getComponents().getFirst()).operator());
  }

  @Test
  public void onFiql_fiqlStringReturned() {
    String fiql = "updated=lt=2005-01-01T00:00:00Z,updated=lt=2005-01-03T00:00:00Z";
    String sort = "sort=title";
    String queryStr = "fiql=" + fiql + "&"+sort;

    QueryComponent queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());
    assertEquals("title", queryComponent.getSorts().getFirst());

    fiql = "name==jim*";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());

    fiql = "(email==*test*;displayName==*user 1*),displayName==test user 2";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());

    fiql = "email!=test";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());

    fiql = "(fileExtension==.jpg,fileExtension==.jpeg);bucket==cnc";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());

    // Check values with accent
    fiql = "name==*éüßãâä*";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());
  }

  @Test
  public void onOrGroupWithTopLevelFilter_andGroupReturned() {

    String content = "(filter[firstName][EQ]=John|filter[lastName][EQ]=John)"
        + "&filter[age][GT]=18";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    FilterGroup root = (FilterGroup) queryComponent.getFilters();

    assertEquals(FilterGroup.Conjunction.AND, root.getConjunction());
    assertEquals(2, root.getComponents().size());

    FilterGroup orGroup = (FilterGroup) root.getComponents().get(0);

    assertEquals(FilterGroup.Conjunction.OR, orGroup.getConjunction());
    assertEquals(2, orGroup.getComponents().size());
  }

  @Test
  public void onNestedOrGroup_nestedFilterGroupsReturned() {

    String content = "(filter[firstName][EQ]=John|"
        + "(filter[lastName][EQ]=John|filter[nickname][EQ]=Johnny))";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    FilterGroup root = (FilterGroup) queryComponent.getFilters();

    assertEquals(FilterGroup.Conjunction.OR, root.getConjunction());
    assertEquals(2, root.getComponents().size());

    FilterGroup nested = (FilterGroup) root.getComponents().get(1);

    assertEquals(FilterGroup.Conjunction.OR, nested.getConjunction());
    assertEquals(2, nested.getComponents().size());
  }

  @Test
  public void onMultipleFilters_existingAndBehaviorPreserved() {

    String content = "filter[firstName][EQ]=John"
        + "&filter[lastName][EQ]=Doe";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    FilterGroup root = (FilterGroup) queryComponent.getFilters();

    assertEquals(FilterGroup.Conjunction.AND, root.getConjunction());
    assertEquals(2, root.getComponents().size());
  }

  @Test
  public void onOrGroupWithOtherExpressions_everythingParsed() {

    String content = "(filter[createdBy.name][EQ]=John"
        + "|filter[updatedBy.name][EQ]=John)"
        + "&sort=position,-name"
        + "&page[limit]=10"
        + "&include=author.name";

    QueryComponent queryComponent = QueryStringParser.parse(content);

    assertEquals(10, queryComponent.getPageLimit());

    assertTrue(
        queryComponent.getSorts().contains("position"));

    assertTrue(
        queryComponent.getSorts().contains("-name"));

    assertTrue(
        queryComponent.getIncludes().contains("author.name"));

    FilterGroup root = (FilterGroup) queryComponent.getFilters();

    assertEquals(FilterGroup.Conjunction.OR, root.getConjunction());
  }

  @Test
public void onComplexFilterTree_structureReturned() {

  String content =
    "(filter[createdBy.name][EQ]=John Doe"
      + "|filter[updatedBy.name][EQ]=John Doe)"
      + "&filter[position][LT]=5";

  QueryComponent queryComponent = QueryStringParser.parse(content);

  FilterGroup root =
    (FilterGroup) queryComponent.getFilters();

  assertEquals(FilterGroup.Conjunction.AND, root.getConjunction());
  assertEquals(2, root.getComponents().size());

  FilterGroup orGroup =
    (FilterGroup) root.getComponents().get(0);

  assertEquals(FilterGroup.Conjunction.OR, orGroup.getConjunction());
  assertEquals(2, orGroup.getComponents().size());

  FilterExpression position =
    (FilterExpression) root.getComponents().get(1);

  assertEquals("position", position.attribute());
}

  @Test
  public void onFiql_reservedWords_StringReturned() {
    String fiql = "(name==\"GRDI_ECO_1000_IN-DB-PAD14-20160820-A_BE-BF2_S0086A7_R2\")";
    String queryStr = "fiql=" + fiql;
    QueryComponent queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());

    fiql = "\"(name==GRDI_ECO_1000_IN-DB-PAD14-20160820-A_BE-BF2_S0086A7_R2)\"";
    queryStr = "fiql=" + fiql;
    queryComponent = QueryStringParser.parse(queryStr);
    assertEquals(fiql, queryComponent.getFiql());
  }

  @Test
  public void onNotLike_negationReturned() {
    FilterNegation notLike = assertInstanceOf(FilterNegation.class,
      QueryStringParser.parse("filter[name][NOT_LIKE]=%ab%").getFilters());
    assertEquals(new FilterExpression("name", Ops.LIKE, "%ab%"), notLike.component());

    FilterNegation notILike = assertInstanceOf(FilterNegation.class,
      QueryStringParser.parse("filter[name][NOT_ILIKE]=%ab%").getFilters());
    assertEquals(new FilterExpression("name", Ops.LIKE_IC, "%ab%"), notILike.component());
  }

  @Test
  public void onQuotedValue_backslashEscapesQuote() {
    assertEquals(new FilterExpression("name", Ops.LIKE, "\"a\\\"b\""),
      QueryStringParser.parse("filter[name][LIKE]=\"a\\\"b\"").getFilters());
    // An escaped backslash doesn't escape the closing quote
    FilterGroup in = assertInstanceOf(FilterGroup.class,
      QueryStringParser.parse("filter[name][IN]=\"a\\\\\",\"b\"").getFilters());
    assertEquals(List.of(
        new FilterExpression("name", Ops.IN, "\"a\\\\\""),
        new FilterExpression("name", Ops.IN, "\"b\"")),
      in.getComponents());
    // A string that ends with a backslash is still read
    assertEquals(new FilterExpression("name", Ops.LIKE, "\"a\\\""),
      QueryStringParser.parse("filter[name][LIKE]=\"a\\\"").getFilters());
    assertEquals(new FilterExpression("name", Ops.LIKE, "\"a\\\""),
      QueryStringParser.parse("filter[name][LIKE]=\"a\\\"&sort=name").getFilters());
  }

  @Test
  public void onNotLikeInsideGroup_structureReturned() {
    FilterGroup fg = QueryStringParser.parse(
      "(filter[name][NOT_ILIKE]=\"%a,b|(c)&d%\"|filter[group][EQ]=aafc)&filter[name][NOT_LIKE]=x%")
      .getFilterGroup().orElseThrow();

    assertEquals(FilterGroup.Conjunction.AND, fg.getConjunction());
    FilterGroup orGroup = assertInstanceOf(FilterGroup.class, fg.getComponents().getFirst());
    assertEquals(FilterGroup.Conjunction.OR, orGroup.getConjunction());
    assertEquals(List.of(
        new FilterNegation(new FilterExpression("name", Ops.LIKE_IC, "\"%a,b|(c)&d%\"")),
        new FilterExpression("group", Ops.EQ, "aafc")),
      orGroup.getComponents());
    assertEquals(new FilterNegation(new FilterExpression("name", Ops.LIKE, "x%")),
      fg.getComponents().getLast());
  }
}
