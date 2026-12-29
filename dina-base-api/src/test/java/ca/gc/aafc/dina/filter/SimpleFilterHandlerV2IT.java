package ca.gc.aafc.dina.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.querydsl.core.types.Ops;

import ca.gc.aafc.dina.BasePostgresItContext;
import ca.gc.aafc.dina.TestDinaBaseApp;
import ca.gc.aafc.dina.config.PersonTestConfig;
import ca.gc.aafc.dina.dto.PersonDTO;
import ca.gc.aafc.dina.entity.Department;
import ca.gc.aafc.dina.entity.Person;
import ca.gc.aafc.dina.exception.UnknownAttributeException;
import ca.gc.aafc.dina.filter.FilterGroup.Conjunction;
import ca.gc.aafc.dina.repository.DinaRepositoryV2;
import ca.gc.aafc.dina.repository.DinaRepositoryV2IT;
import ca.gc.aafc.dina.testsupport.factories.TestableEntityFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@SpringBootTest(classes = {TestDinaBaseApp.class, DinaRepositoryV2IT.RepoV2TestConfig.class,
  PersonTestConfig.class})
@Transactional
public class SimpleFilterHandlerV2IT extends BasePostgresItContext {

  @Autowired
  private DinaRepositoryV2<PersonDTO, Person> personRepository;

  @Inject
  private EntityManager entityManager;

  @Test
  public void searchEmployees_whenNameFilterIsEq_filteredEmployeesAreReturned() {
    String expectedEmpName = "e2";
    
    Person emp1 = Person.builder().uuid(UUID.randomUUID()).name("e1").build();
    Person emp2 = Person.builder().uuid(UUID.randomUUID()).name(expectedEmpName).build();
    Person emp3 = Person.builder().uuid(UUID.randomUUID()).name("e3").build();
    Person emp20 = Person.builder().uuid(UUID.randomUUID()).name("e20").build();
    
    for (Person newPerson : Arrays.asList(emp1, emp2, emp3, emp20)) {
      entityManager.persist(newPerson);
    }

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("name", Ops.EQ, expectedEmpName))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(expectedEmpName),
      personDtos.resourceList().stream().map( m -> m.getDto().getName()).collect(Collectors.toList())
    );
  }

  @Test
  public void searchEmployees_whenNameFilterIsIn_filteredEmployeesAreReturned() {
    List<String> expectedEmpNames = List.of("e1", "e4");

    Person emp1 = Person.builder().uuid(UUID.randomUUID()).name("e1").build();
    Person emp2 = Person.builder().uuid(UUID.randomUUID()).name("e2").build();
    Person emp3 = Person.builder().uuid(UUID.randomUUID()).name("e3").build();
    Person emp20 = Person.builder().uuid(UUID.randomUUID()).name("e4").build();

    for (Person newPerson : Arrays.asList(emp1, emp2, emp3, emp20)) {
      entityManager.persist(newPerson);
    }

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("name", Ops.IN, String.join(",", expectedEmpNames)))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(expectedEmpNames,
      personDtos.resourceList().stream().map( m -> m.getDto().getName()).collect(Collectors.toList())
    );
  }


  @Test
  public void searchEmployees_whenNameFilterIsEqList_filteredEmployeesAreReturned() {
    Person emp1 = Person.builder().uuid(UUID.randomUUID()).name("e1").build();
    Person emp2 = Person.builder().uuid(UUID.randomUUID()).name("e2").build();
    Person emp3 = Person.builder().uuid(UUID.randomUUID()).name("e3").build();

    for (Person newPerson : Arrays.asList(emp1, emp2, emp3)) {
      entityManager.persist(newPerson);
    }

    QueryComponent qc = QueryComponent.builder()
        .filters(FilterGroup.builder()
            .conjunction(Conjunction.OR)
            .component(new FilterExpression("name", Ops.EQ, "e1"))
            .component(new FilterExpression("name", Ops.EQ, "e2"))
            .build())
        .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(2, personDtos.resourceList().size());
    assertEquals(List.of("e1", "e2"),
      personDtos.resourceList().stream().map( m -> m.getDto().getName()).collect(Collectors.toList())
    );
  }

  @Test
  public void searchEmployees_whenNameFilterIsLike_filteredEmployeesAreReturned() {
    String expectedEmpName = "e2abc";

    Person emp1 = Person.builder().uuid(UUID.randomUUID()).name("e1").build();
    Person emp2 = Person.builder().uuid(UUID.randomUUID()).name(expectedEmpName).build();
    Person emp3 = Person.builder().uuid(UUID.randomUUID()).name("e3").build();
    Person emp20 = Person.builder().uuid(UUID.randomUUID()).name("e20").build();

    for (Person newPerson : Arrays.asList(emp1, emp2, emp3, emp20)) {
      entityManager.persist(newPerson);
    }

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("name", Ops.LIKE,
        expectedEmpName.replace("c", "%")))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(expectedEmpName),
      personDtos.resourceList().stream().map( m -> m.getDto().getName()).collect(Collectors.toList())
    );
  }

  @Test
  public void searchEmployees_whenNameFilterIsILikeWithAccent_filteredEmployeesAreReturned() {
    for (String name : List.of("Léa", "léo", "Paul")) {
      entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name(name).build());
    }

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("name", Ops.LIKE_IC, "%Lé%"))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of("Léa", "léo"),
      personDtos.resourceList().stream().map(m -> m.getDto().getName()).sorted().collect(Collectors.toList())
    );
  }

  @Test
  public void searchEmployees_unknownSort_exception() {
    String sortQuery = "sort=abc";
    assertThrows(UnknownAttributeException.class, () -> this.personRepository.getAll(sortQuery));
  }

  /**
   * Case-insensitive like
   */
  @Test
  public void searchEmployees_whenNameFilterIsILike_filteredEmployeesAreReturned() {
    String expectedEmpName = "E2ABC";

    Person emp1 = Person.builder().uuid(UUID.randomUUID()).name("E1").build();
    Person emp2 = Person.builder().uuid(UUID.randomUUID()).name(expectedEmpName).build();
    Person emp3 = Person.builder().uuid(UUID.randomUUID()).name("E3").build();
    Person emp20 = Person.builder().uuid(UUID.randomUUID()).name("E20").build();

    for (Person newPerson : Arrays.asList(emp1, emp2, emp3, emp20)) {
      entityManager.persist(newPerson);
    }

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("name", Ops.LIKE_IC,
        expectedEmpName.replace("C", "%").toLowerCase()))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(expectedEmpName),
      personDtos.resourceList().stream().map( m -> m.getDto().getName()).collect(Collectors.toList())
    );
  }

  @Test
  public void getRestriction_EqualsNull_FiltersOnEqualsNull() {
    Person hasCreatedBy = Person.builder().uuid(UUID.randomUUID()).name(
      TestableEntityFactory.generateRandomNameLettersOnly(7)).createdBy("Created By").build();
    Person noCreatedBy = Person.builder().uuid(UUID.randomUUID())
      .name(TestableEntityFactory.generateRandomNameLettersOnly(7)).build();
    entityManager.persist(hasCreatedBy);
    entityManager.persist(noCreatedBy);

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("createdBy", Ops.EQ, null))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(noCreatedBy.getName()),
      personDtos.resourceList().stream().map( r -> r.getDto().getName()).collect(Collectors.toList()));
  }

  @Test
  public void getRestriction_EqualsNotNull_FiltersOnEqualsNotNull() {
    Person hasCreatedBy = Person.builder().uuid(UUID.randomUUID()).name(
      TestableEntityFactory.generateRandomNameLettersOnly(7)).createdBy("Created By").build();
    Person noCreatedBy = Person.builder().uuid(UUID.randomUUID())
      .name(TestableEntityFactory.generateRandomNameLettersOnly(7)).build();
    entityManager.persist(hasCreatedBy);
    entityManager.persist(noCreatedBy);

    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("createdBy", Ops.NE, null))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(hasCreatedBy.getName()),
      personDtos.resourceList().stream().map( r -> r.getDto().getName()).collect(Collectors.toList()));
  }

  @Test
  public void getRestriction_whenFieldIsUuid_filtersByUuid() {
    Person person1 = Person.builder().uuid(UUID.randomUUID()).name("person1").build();
    Person person2 = Person.builder().uuid(UUID.randomUUID()).name("person2").build();
    entityManager.persist(person1);
    entityManager.persist(person2);

    // Filter by uuid
    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("uuid", Ops.EQ,  person1.getUuid().toString()))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(List.of(person1.getUuid()),
      personDtos.resourceList().stream().map(m -> m.getDto().getUuid()).collect(Collectors.toList())
    );
  }

  @Test
  public void getRestriction_whenFieldIsOffsetDateTime_filtersByOffsetDateTime() {
    OffsetDateTime creationDateTime = OffsetDateTime.parse("2013-07-01T17:55:13-07:00");

    Person person1 = Person.builder().uuid(UUID.randomUUID()).name("person1").createdOn(creationDateTime).build();
    Person person2 = Person.builder().uuid(UUID.randomUUID()).name("person2").createdOn(creationDateTime).build();
    entityManager.persist(person1);
    entityManager.persist(person2);
    creationDateTime = person1.getCreatedOn();

    // Filter by offsetDateTime:
    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("createdOn", Ops.EQ, creationDateTime.toString()))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(
      Arrays.asList(person1.getCreatedOn(), person2.getCreatedOn()),
      personDtos.resourceList().stream().map( m -> m.getDto().getCreatedOn()).collect(Collectors.toList())
    );

    // try with greater or equals (goe)
    qc = QueryComponent.builder()
      .filters(new FilterExpression("createdOn", Ops.GOE, creationDateTime.toString()))
      .build();

    personDtos = this.personRepository.getAll(qc);
    assertEquals(
      Arrays.asList(person1.getCreatedOn(), person2.getCreatedOn()),
      personDtos.resourceList().stream().map( m -> m.getDto().getCreatedOn()).collect(Collectors.toList())
    );
  }

  @Test
  public void findAllQueryComponent_whenComparable_filtersApplied() {

    Person person1 = Person.builder().uuid(UUID.randomUUID()).name("person1").room(1).build();
    Person person2 = Person.builder().uuid(UUID.randomUUID()).name("person2").room(2).build();
    Person person3 = Person.builder().uuid(UUID.randomUUID()).name("person3").room(3).build();

    entityManager.persist(person1);
    entityManager.persist(person2);
    entityManager.persist(person3);

    // try filtering by the different operators (LT, LOE, GT, GOE)
    QueryComponent qc = QueryComponent.builder()
      .filters(new FilterExpression("room", Ops.LT, "3"))
      .build();

    var personDtos = this.personRepository.getAll(qc);
    assertEquals(
      List.of(1, 2),
      personDtos.resourceList().stream().map( m -> m.getDto().getRoom()).collect(Collectors.toList())
    );

    qc = QueryComponent.builder()
      .filters(new FilterExpression("room", Ops.GT, "2"))
      .build();

    personDtos = this.personRepository.getAll(qc);
    assertEquals(
      List.of(3),
      personDtos.resourceList().stream().map( m -> m.getDto().getRoom()).collect(Collectors.toList())
    );

    qc = QueryComponent.builder()
      .filters(new FilterExpression("room", Ops.GOE, "2"))
      .build();

    personDtos = this.personRepository.getAll(qc);
    assertEquals(
      List.of(2, 3),
      personDtos.resourceList().stream().map( m -> m.getDto().getRoom()).collect(Collectors.toList())
    );

    qc = QueryComponent.builder()
      .filters(new FilterExpression("room", Ops.LOE, "2"))
      .build();

    personDtos = this.personRepository.getAll(qc);
    assertEquals(
      List.of(1, 2),
      personDtos.resourceList().stream().map( m -> m.getDto().getRoom()).collect(Collectors.toList())
    );
  }

  @Test
  public void searchEmployees_whenNameFilterIsNotLike_filteredEmployeesAreReturned() {
    persistPersonsWithNames("Alpha", "alpha", "Beta", null);

    assertEquals(List.of("Beta", "alpha"), findNames("filter[name][NOT_LIKE]=%Alp%"));
    // Like SQL, a null name doesn't match the negation
    assertEquals(List.of("Beta"), findNames("filter[name][NOT_ILIKE]=%ALP%"));
    assertEquals(List.of("Alpha", "Beta"),
      findNames("(filter[name][NOT_ILIKE]=%alp%|filter[name][EQ]=Alpha)"));
    assertEquals(List.of("alpha"),
      findNames("filter[name][NOT_LIKE]=B%&filter[name][NOT_LIKE]=A%"));
  }

  @Test
  public void searchEmployees_whenPatternIsQuoted_escapedCharactersAreLiteral() {
    persistPersonsWithNames("CNC_12", "CNC-12", "a\\b", "O'Brien (C++), 70%");

    // In a quoted pattern, \" is a double quote
    entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name("5\"").group("quote").build());
    entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name("50").group("quote").build());
    assertEquals(List.of("50"),
      findNames("filter[name][NOT_ILIKE]=\"%5\\\"%\"&filter[group][EQ]=quote"));
    assertEquals(List.of("5\""), findNames("filter[name][IN]=\"5\\\"\",\"x\""));
    entityManager.createQuery("delete from Person where group = 'quote'").executeUpdate();

    assertEquals(List.of("CNC-12", "CNC_12"), findNames("filter[name][ILIKE]=%cnc_12%"));
    assertEquals(List.of("CNC_12"), findNames("filter[name][ILIKE]=\"%cnc\\_12%\""));
    assertEquals(List.of("CNC-12", "O'Brien (C++), 70%", "a\\b"),
      findNames("filter[name][NOT_ILIKE]=\"%cnc\\_12%\""));
    assertEquals(List.of("a\\b"), findNames("filter[name][LIKE]=\"%\\\\%\""));
    assertEquals(List.of("O'Brien (C++), 70%"),
      findNames("filter[name][LIKE]=\"O'Brien (C++), 70\\%\""));

    assertThrows(IllegalArgumentException.class, () -> findNames("filter[name][LIKE]=\"a\\\""));
  }

  @Test
  public void searchEmployees_whenValueIsNullString_filtersOnNull() {
    Department department = Department.builder().uuid(UUID.randomUUID()).name("dep").location("ottawa").build();
    entityManager.persist(department);
    entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name("all").group("g")
      .nickNames(new String[] {"nick"}).room(1).department(department).build());
    entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name("none").build());

    for (String attribute : List.of("group", "nickNames", "room", "department", "department.name")) {
      assertEquals(List.of("none"), findNames("filter[" + attribute + "][EQ]=null"), attribute);
      assertEquals(List.of("all"), findNames("filter[" + attribute + "][NEQ]=null"), attribute);
    }

    // The relationship is optional in an OR, also when it's used by several conditions
    assertEquals(List.of("all", "none"),
      findNames("(filter[department.name][EQ]=null|filter[department.name][ILIKE]=%dep%)"));
    assertEquals(List.of("all", "none"), findNames("filter[department.name][EQ]=null,dep"));
    assertEquals(List.of("all", "none"),
      findNames("(filter[department.name][EQ]=dep|filter[name][EQ]=none)"));
    assertEquals(List.of("all"), findNames("filter[department.name][NEQ]=other"));

    // A relationship can only be compared with null
    assertThrows(UnknownAttributeException.class, () -> findNames("filter[department][EQ]=dep"));
    assertThrows(UnknownAttributeException.class, () -> findNames("filter[department.unknown][EQ]=null"));
  }

  private void persistPersonsWithNames(String... names) {
    for (String name : names) {
      entityManager.persist(Person.builder().uuid(UUID.randomUUID()).name(name).build());
    }
  }

  /**
   * Returns the sorted names of the persons matching the query string.
   */
  private List<String> findNames(String queryString) {
    return personRepository.getAll(queryString).resourceList().stream()
      .map(m -> m.getDto().getName()).sorted().toList();
  }
}
