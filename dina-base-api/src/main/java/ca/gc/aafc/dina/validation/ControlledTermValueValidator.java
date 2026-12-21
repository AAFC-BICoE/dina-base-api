package ca.gc.aafc.dina.validation;

import org.springframework.context.MessageSource;
import org.springframework.validation.Errors;

import ca.gc.aafc.dina.entity.ControlledVocabulary;
import ca.gc.aafc.dina.entity.ControlledVocabularyItem;
import ca.gc.aafc.dina.entity.DinaEntity;
import ca.gc.aafc.dina.service.ControlledVocabularyItemService;
import ca.gc.aafc.dina.service.ControlledVocabularyService;

import java.util.UUID;
import jakarta.inject.Named;
import lombok.NonNull;

import static ca.gc.aafc.dina.entity.ControlledVocabulary.ControlledVocabularyClass.CONTROLLED_TERM;

/**
 * Validator tailored to validate keys of {@link ControlledVocabularyItem} when the vocabulary class is
 * {@code CONTROLLED_TERM}. The vocabulary can be identified by key or UUID.
 */
public abstract class ControlledTermValueValidator<T extends ControlledVocabulary, E extends ControlledVocabularyItem> extends BaseControlledVocabularyValueValidator<E> {

  private final ControlledVocabularyService<T> vocabService;

  public ControlledTermValueValidator(
    @Named("validationMessageSource") MessageSource messageSource,
    ControlledVocabularyService<T> vocabService,
    @NonNull ControlledVocabularyItemService<E> vocabItemService
  ) {
    super(messageSource, vocabItemService);
    this.vocabService = vocabService;
  }

  /**
   * Validates a controlled-term item key against a vocabulary identified by key.
   *
   * @param entity the entity associated with the validation
   * @param vocabKey the key of the controlled-term vocabulary
   * @param vocabItemKey the key of the controlled-term item
   * @throws jakarta.validation.ValidationException if no controlled-term vocabulary is found or the item key is invalid
   */
  public <D extends DinaEntity> void validate(D entity, String vocabKey, String vocabItemKey) {
    validate(entity, vocabService.findOneByKey(vocabKey), vocabKey, vocabItemKey, CONTROLLED_VOCABULARY_INVALID_KEY);
  }

  /**
   * Validates a controlled-term item key against a controlled vocabulary identified by UUID.
   * A null UUID is treated as a vocabulary that cannot be found.
   *
   * @param entity the entity associated with the validation
   * @param vocabUuid the UUID of the controlled-term vocabulary
   * @param vocabItemKey the key of the controlled-term item
   * @throws jakarta.validation.ValidationException if no controlled-term vocabulary is found or the item key is invalid
   */
  public <D extends DinaEntity> void validate(D entity, UUID vocabUuid, String vocabItemKey) {
    validate(entity, vocabUuid == null ? null : vocabService.findOne(vocabUuid, ControlledVocabulary.class),
      vocabUuid == null ? null : vocabUuid.toString(), vocabItemKey, CONTROLLED_VOCABULARY_UUID_NOT_FOUND);
  }

  private <D extends DinaEntity> void validate(
    D entity, ControlledVocabulary vocab, String vocabIdentifier, String vocabItemKey, String vocabErrorCode
  ) {
    Errors errors = ValidationErrorsHelper.newErrorsObject(entity);
    if (vocab == null || CONTROLLED_TERM != vocab.getVocabClass()) {
      errors.reject(vocabErrorCode, getMessageForKey(vocabErrorCode, vocabIdentifier));
      ValidationErrorsHelper.errorsToValidationException(errors);
    }

    validateKey(vocabItemKey, () -> vocabItemService.findOneByKey(vocabItemKey.toLowerCase(), vocab.getUuid(), null), errors);
    ValidationErrorsHelper.errorsToValidationException(errors);
  }
}
