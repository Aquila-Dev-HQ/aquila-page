package dev.aquilacms.page.template;

import dev.aquilacms.page.PageTemplate;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.Set;

/**
 * No two slots of a template have the same key, because the key is all a block remembers of the slot it is in.
 *
 * <p>A validation rule of our own, for Jakarta Bean Validation (which also checks {@code @NotBlank}). The annotation
 * goes on the class, as the rule is about several slots together, and names the {@link Validator} that decides.
 */
@Documented
@Constraint(validatedBy = UniqueSlotKeys.Validator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface UniqueSlotKeys {

    String message() default "two slots have the same key; give each its own";

    // Every constraint annotation must have these two; they are not used here.
    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<UniqueSlotKeys, PageTemplate> {

        @Override
        public boolean isValid(PageTemplate template, ConstraintValidatorContext context) {
            Set<String> seen = new HashSet<>();
            // A slot without a key is refused by its own rule.
            if (template.getSlots().stream().map(TemplateSlot::getKey).allMatch(key -> key == null || seen.add(key))) {
                return true;
            }
            // An error of a rule on a class belongs to no field; this moves it to "slots", where the form can show it.
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("slots").addConstraintViolation();
            return false;
        }
    }
}
