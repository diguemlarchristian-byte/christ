package holyflame.administration;

import holyflame.administration.model.Devoir;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * La nature du travail donne par l'enseignant : devoir a la maison, exercices, TD ou TP.
 *
 * Avant ce champ, un TP et une redaction ne se distinguaient que par leur titre. Les parents
 * doivent lire la nature du travail sans ouvrir la piece jointe, et les milliers de lignes
 * deja en base n'en portent aucune.
 */
@DisplayName("La nature d'un travail donne par l'enseignant")
class DevoirTypeTravailTest {

    private Devoir avecType(String type) {
        Devoir devoir = new Devoir();
        devoir.setType(type);
        return devoir;
    }

    /**
     * Le cas de toutes les lignes anterieures au champ. Un travail sans nature doit rester
     * lisible chez le parent, pas afficher un vide ou un « null ».
     */
    @Test
    @DisplayName("sans nature, c'est un devoir a la maison")
    void sansNatureCestUnDevoirALaMaison() {
        assertEquals(Devoir.TYPE_DEVOIR, avecType(null).typeNormalise());
        assertEquals(Devoir.TYPE_DEVOIR, avecType("").typeNormalise());
        assertEquals(Devoir.TYPE_DEVOIR, avecType("   ").typeNormalise());
        assertEquals("Devoir à la maison", avecType(null).libelleType());
    }

    @Test
    @DisplayName("nomme chaque nature en toutes lettres")
    void nommeChaqueNatureEnToutesLettres() {
        assertEquals("Exercices", avecType(Devoir.TYPE_EXERCICE).libelleType());
        assertEquals("Travaux dirigés", avecType(Devoir.TYPE_TD).libelleType());
        assertEquals("Travaux pratiques", avecType(Devoir.TYPE_TP).libelleType());
        assertEquals("Devoir à la maison", avecType(Devoir.TYPE_DEVOIR).libelleType());
    }

    /** Le formulaire envoie ce que contient le menu deroulant, mais une URL se bricole. */
    @Test
    @DisplayName("accepte la casse et les espaces du formulaire")
    void accepteLaCasseEtLesEspacesDuFormulaire() {
        assertEquals(Devoir.TYPE_TD, avecType(" td ").typeNormalise());
        assertEquals(Devoir.TYPE_EXERCICE, avecType("exercice").typeNormalise());
    }

    /**
     * Une valeur inattendue ne doit pas faire disparaitre le travail de la page du parent :
     * elle retombe sur la nature la plus courante.
     */
    @Test
    @DisplayName("retombe sur le devoir devant une valeur inconnue")
    void retombeSurLeDevoirDevantUneValeurInconnue() {
        assertEquals(Devoir.TYPE_DEVOIR, avecType("PROJET").typeNormalise());
        assertEquals("Devoir à la maison", avecType("PROJET").libelleType());
    }
}
