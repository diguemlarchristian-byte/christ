package holyflame.administration;

import holyflame.administration.model.CritereAdmission;
import holyflame.administration.repository.CritereAdmissionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La table de la grille d'admission existe-t-elle vraiment ?
 *
 * Question idiote en apparence, et pourtant : pendant des semaines elle n'existait pas. Le
 * champ « precision » porte un mot reserve de MySQL, le CREATE TABLE echouait, Hibernate
 * journalisait l'echec et demarrait quand meme. L'ecran de la grille renvoyait 500 a chaque
 * ouverture, et les 298 tests passaient — parce qu'aucun n'ecrivait un critere en base.
 *
 * Celui-ci en ecrit un, le relit, et verifie que le texte long revient intact. Sur une base
 * ou la table manque, il echoue au premier save, ce qui est exactement le moment ou l'on
 * veut l'apprendre.
 *
 * MotsReservesSqlTest couvre le meme defaut sans base, en relisant le code. Les deux se
 * completent : l'un attrape le cas general tot, l'autre prouve le cas reel sur le moteur
 * reellement utilise.
 */
@SpringBootTest
@Transactional
@DisplayName("Grille d'admission, en base")
class GrilleAdmissionPersistenceTest {

    @Autowired
    private CritereAdmissionRepository criteres;

    @Test
    @DisplayName("un critere s'enregistre et se relit, precision comprise")
    void unCritereSEnregistreEtSeRelit() {
        Long etablissement = 999_001L;

        CritereAdmission critere = new CritereAdmission();
        critere.setEtablissementId(etablissement);
        critere.setLibelle("Bulletin de l'annee precedente");
        critere.setPrecision("Moyenne generale et appreciation du conseil de classe. "
            + "On regarde la progression autant que le niveau atteint.");
        critere.setPoids(3.0);
        critere.setOrdre(1);

        CritereAdmission enregistre = criteres.save(critere);
        criteres.flush();

        assertTrue(enregistre.getId() != null, "le critere doit recevoir un identifiant");

        List<CritereAdmission> relus =
            criteres.findByEtablissementIdAndActifTrueOrderByOrdreAsc(etablissement);

        assertEquals(1, relus.size(), "le critere enregistre doit etre retrouve");
        assertEquals("Moyenne generale et appreciation du conseil de classe. "
            + "On regarde la progression autant que le niveau atteint.",
            relus.get(0).getPrecision(),
            "la precision doit revenir intacte : c'est la colonne dont le nom posait probleme");
        assertEquals(3.0, relus.get(0).getPoids());
    }

    @Test
    @DisplayName("un critere retire reste en base, pour ne pas effacer un raisonnement passe")
    void unCritereRetireResteEnBase() {
        Long etablissement = 999_002L;

        CritereAdmission critere = new CritereAdmission();
        critere.setEtablissementId(etablissement);
        critere.setLibelle("Entretien avec la famille");
        critere.setPoids(1.0);
        critere.setOrdre(2);
        critere.setActif(false);
        criteres.save(critere);
        criteres.flush();

        assertTrue(criteres.findByEtablissementIdAndActifTrueOrderByOrdreAsc(etablissement).isEmpty(),
            "un critere retire ne doit plus figurer dans la grille active");
        assertEquals(1, criteres.findByEtablissementIdOrderByOrdreAsc(etablissement).size(),
            "mais il doit rester consultable : les dossiers deja notes portent encore ses notes");
    }
}
