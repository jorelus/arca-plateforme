package ht.arca.plateforme.rh.domaine;

import ht.arca.plateforme.commun.securite.Chiffreur;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/** Le numéro de la carte de débit n'est jamais écrit en clair dans la base. */
@Component
@Converter
public class NumeroCarteChiffre implements AttributeConverter<String, String> {

    private final Chiffreur chiffreur;

    public NumeroCarteChiffre(Chiffreur chiffreur) {
        this.chiffreur = chiffreur;
    }

    @Override
    public String convertToDatabaseColumn(String clair) {
        return clair == null ? null : chiffreur.chiffrer(clair);
    }

    @Override
    public String convertToEntityAttribute(String chiffre) {
        return chiffre == null ? null : chiffreur.dechiffrer(chiffre);
    }
}
