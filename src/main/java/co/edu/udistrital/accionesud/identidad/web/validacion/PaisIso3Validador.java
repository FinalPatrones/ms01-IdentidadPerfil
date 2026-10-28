package co.edu.udistrital.accionesud.identidad.web.validacion;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.Set;

/** Valida contra la lista ISO 3166-1 alfa-3 del JDK. */
public class PaisIso3Validador implements ConstraintValidator<PaisIso3, String> {

    private static final Set<String> PAISES = Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA3);

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext contexto) {
        return valor == null || PAISES.contains(valor);
    }
}
