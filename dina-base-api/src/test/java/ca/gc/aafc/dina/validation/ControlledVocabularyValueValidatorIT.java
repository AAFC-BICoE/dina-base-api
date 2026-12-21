package ca.gc.aafc.dina.validation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

import ca.gc.aafc.dina.TestDinaBaseApp;
import ca.gc.aafc.dina.entity.ControlledVocabulary;
import ca.gc.aafc.dina.entity.MyControlledVocabulary;
import ca.gc.aafc.dina.entity.MyControlledVocabularyItem;
import ca.gc.aafc.dina.entity.Person;
import ca.gc.aafc.dina.entity.DinaEntity;
import ca.gc.aafc.dina.i18n.MultilingualDescription;
import ca.gc.aafc.dina.service.ControlledVocabularyItemService;
import ca.gc.aafc.dina.service.ControlledVocabularyService;
import ca.gc.aafc.dina.service.ControlledVocabularyServiceIT;
import ca.gc.aafc.dina.testsupport.PostgresTestContainerInitializer;
import ca.gc.aafc.dina.vocabulary.TypedVocabularyElement;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Data;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.ValidationException;

@SpringBootTest(classes = TestDinaBaseApp.class)
@ContextConfiguration(initializers = { PostgresTestContainerInitializer.class })
@Import(ControlledVocabularyServiceIT.MyControlledVocabularyServiceTestConfig.class)
@Transactional
public class ControlledVocabularyValueValidatorIT {

  public static final String CONTROLLED_VOCAB_CREATED_BY = "system";

  @Data
  @Builder
  static class TestManagedAttributeUsage implements DinaEntity {
    private Integer id;
    private UUID uuid;
    private Map<String, String> managedAttributes;
    private String createdBy;
    private OffsetDateTime createdOn;
  }

  @Inject
  private ControlledVocabularyService<MyControlledVocabulary> controlledVocabularyService;

  @Inject
  private ControlledVocabularyItemService<MyControlledVocabularyItem> controlledVocabularyItemService;

  @Inject
  private ManagedAttributeValueValidatorV2<MyControlledVocabularyItem> myControlledVocabularyValueValidator;

  @Inject
  private ControlledTermValueValidator<MyControlledVocabulary, MyControlledVocabularyItem> myControlledTermValueValidator;

  @Inject
  private QualifiedValueValidator<MyControlledVocabulary, MyControlledVocabularyItem> myQualifiedValueValidator;

  @Test
  void test_managedAttribute() {

    MyControlledVocabulary managedAttribute = controlledVocabularyService
      .create(MyControlledVocabulary.builder()
        .uuid(ControlledVocabularyServiceIT.CONTROLLED_VOCAB_UUID)
        .type(ControlledVocabulary.ControlledVocabularyType.MANAGED_ATTRIBUTE)
        .vocabClass(ControlledVocabulary.ControlledVocabularyClass.QUALIFIED_VALUE)
        .name("Managed Attribute")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    MyControlledVocabularyItem managedAttributeItem = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.INTEGER)
        .group("grp")
        .name("managed attribute 1")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(managedAttribute).build());

    ((ControlledVocabularyServiceIT.MyControlledVocabularyServiceTestConfig.MyManagedAttributeValueValidator)myControlledVocabularyValueValidator).setControlledVocabularyUuid(ControlledVocabularyServiceIT.CONTROLLED_VOCAB_UUID);
    TestManagedAttributeUsage ma = TestManagedAttributeUsage
      .builder()
      .managedAttributes(Map.of("managed_attribute_1_integer", "12"))
      .build();
    myControlledVocabularyValueValidator.validate(ma, ma.getManagedAttributes());

    assertTrue(myControlledVocabularyValueValidator.isApplicableTo(managedAttributeItem));

    // try invalid value
    ma.setManagedAttributes(Map.of("managed_attribute_1", "xy"));
    assertThrows(
      ValidationException.class, () -> myControlledVocabularyValueValidator.validate(ma, ma.getManagedAttributes()));
  }

  @Test
  void test_managedAttribute_withContext() {

    MyControlledVocabulary managedAttribute = controlledVocabularyService
      .create(MyControlledVocabulary.builder()
        .uuid(ControlledVocabularyServiceIT.CONTROLLED_VOCAB_UUID)
        .type(ControlledVocabulary.ControlledVocabularyType.MANAGED_ATTRIBUTE)
        .vocabClass(ControlledVocabulary.ControlledVocabularyClass.QUALIFIED_VALUE)
        .name("Managed Attribute")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    MyControlledVocabularyItem item1 = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.INTEGER)
        .dinaComponent("Context1")
        .group("grp")
        .name("vocab1")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(managedAttribute).build());
    controlledVocabularyItemService.update(item1);

    MyControlledVocabularyItem item2 = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.STRING)
        .dinaComponent("Context2")
        .group("grp")
        .name("vocab1")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(managedAttribute).build());

    ((ControlledVocabularyServiceIT.MyControlledVocabularyServiceTestConfig.MyManagedAttributeValueValidator)myControlledVocabularyValueValidator).setControlledVocabularyUuid(ControlledVocabularyServiceIT.CONTROLLED_VOCAB_UUID);
    ((ControlledVocabularyServiceIT.MyControlledVocabularyServiceTestConfig.MyManagedAttributeValueValidator)myControlledVocabularyValueValidator).setDinaComponent("Context1");
    TestManagedAttributeUsage ma = TestManagedAttributeUsage
      .builder()
      .managedAttributes(Map.of("vocab_1_integer", "12"))
      .build();
    myControlledVocabularyValueValidator.validate(ma, ma.getManagedAttributes());

    ((ControlledVocabularyServiceIT.MyControlledVocabularyServiceTestConfig.MyManagedAttributeValueValidator)myControlledVocabularyValueValidator).setDinaComponent("Context2");
    ma.setManagedAttributes(Map.of("vocab_1", "xy"));
    myControlledVocabularyValueValidator.validate(ma, ma.getManagedAttributes());
  }

  @Test
  void test_controlledTerm() {
    UUID controlledVocabularyUuid = UUID.randomUUID();

    MyControlledVocabulary managedAttribute = controlledVocabularyService
      .create(MyControlledVocabulary.builder()
        .uuid(controlledVocabularyUuid)
        .type(ControlledVocabulary.ControlledVocabularyType.SYSTEM)
        .vocabClass(ControlledVocabulary.ControlledVocabularyClass.CONTROLLED_TERM)
        .name("Controlled Term")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    MyControlledVocabularyItem managedAttributeItem = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .group("grp")
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.STRING)
        .name("controlled term 1")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(managedAttribute).build());

    Person p = Person.builder().build();
    myControlledTermValueValidator.validate(p, "controlled_term", "Controlled_Term_1");
    myControlledTermValueValidator.validate(p, controlledVocabularyUuid, "Controlled_Term_1");

    // try invalid key
    assertThrows(
      ValidationException.class, () -> myControlledTermValueValidator.validate(p, "controlled_term", "Controlled_Term_Invalid"));
    assertThrows(
      ValidationException.class, () -> myControlledTermValueValidator.validate(p, UUID.randomUUID(), "Controlled_Term_1"));
    UUID invalidVocabularyUuid = UUID.randomUUID();
    ValidationException invalidUuidException = assertThrows(
      ValidationException.class, () -> myControlledTermValueValidator.validate(p, invalidVocabularyUuid, "Controlled_Term_1"));
    assertTrue(invalidUuidException.getMessage().contains(invalidVocabularyUuid.toString()));
    assertThrows(
      ValidationException.class, () -> myControlledTermValueValidator.validate(p, (UUID) null, "Controlled_Term_1"));
  }

  @Test
  void testEmptyDescription() {
    UUID controlledVocabularyUuid = UUID.randomUUID();
    MyControlledVocabulary managedAttribute = controlledVocabularyService
        .create(MyControlledVocabulary.builder()
            .uuid(controlledVocabularyUuid)
            .type(ControlledVocabulary.ControlledVocabularyType.SYSTEM)
            .vocabClass(ControlledVocabulary.ControlledVocabularyClass.CONTROLLED_TERM)
            .name("Controlled Term")
            .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    var exception = assertThrows(ValidationException.class, () -> controlledVocabularyItemService
        .create(MyControlledVocabularyItem.builder()
            .uuid(UUID.randomUUID())
            .group("grp")
            .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.STRING)
            .name("controlled term 1")
            .createdBy(CONTROLLED_VOCAB_CREATED_BY)
            .multilingualDescription(MultilingualDescription.builder().build())
            .controlledVocabulary(managedAttribute).build()));

    assertTrue(exception.getMessage().contains("description"));

    var exception2 = assertThrows(ValidationException.class, () -> controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .group("grp")
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.STRING)
        .name("controlled term 1")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .multilingualDescription(MultilingualDescription.builder().descriptions(List.of(MultilingualDescription.MultilingualPair.of("en", ""))).build())
        .controlledVocabulary(managedAttribute).build()));
    assertTrue(exception2.getMessage().contains("empty"));

  }

  @Test
  void test_qualifiedValueValidator() {
    UUID controlledVocabularyUuid = UUID.randomUUID();

    MyControlledVocabulary managedAttribute = controlledVocabularyService
      .create(MyControlledVocabulary.builder()
        .uuid(controlledVocabularyUuid)
        .type(ControlledVocabulary.ControlledVocabularyType.SYSTEM)
        .vocabClass(ControlledVocabulary.ControlledVocabularyClass.QUALIFIED_VALUE)
        .name("Controlled Vocabulary With Values")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    MyControlledVocabularyItem managedAttributeItem = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .group("grp")
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.DATE)
        .name("the date")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(managedAttribute).build());
    controlledVocabularyItemService.update(managedAttributeItem);

    Person p = Person.builder().build();
    myQualifiedValueValidator.validate(p, "controlled_vocabulary_with_values", "the_date", "2025-06-01");

    // try invalid value
    assertThrows(
      ValidationException.class, () -> myQualifiedValueValidator.validate(p, "controlled_vocabulary_with_values", "the_date", "abc"));
  }

  @Test
  void test_IdentifierType() {
    UUID controlledVocabularyUuid = UUID.randomUUID();

    MyControlledVocabulary identifierType = controlledVocabularyService
      .create(MyControlledVocabulary.builder()
        .uuid(controlledVocabularyUuid)
        .type(ControlledVocabulary.ControlledVocabularyType.SYSTEM)
        .vocabClass(ControlledVocabulary.ControlledVocabularyClass.CONTROLLED_TERM)
        .name("Identifier Type")
        .createdBy(CONTROLLED_VOCAB_CREATED_BY).build());

    MyControlledVocabularyItem identifierTypeItem = controlledVocabularyItemService
      .create(MyControlledVocabularyItem.builder()
        .uuid(UUID.randomUUID())
        .uriTemplate("https://abc.abc/$1")
        .group(CONTROLLED_VOCAB_CREATED_BY)
        .name("ABC Identifier")
        .vocabularyElementType(TypedVocabularyElement.VocabularyElementType.STRING)
        .createdBy(CONTROLLED_VOCAB_CREATED_BY)
        .controlledVocabulary(identifierType)
        .build());
  }
}
