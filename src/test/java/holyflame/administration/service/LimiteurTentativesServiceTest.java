package holyflame.administration.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le compteur d'essais rates qui protege les codes d'acces.
 *
 * Il garde une porte que Spring Security ne gardait pas : le code secret pere/mere que le
 * parent saisit pour rattacher un enfant a son compte. Seul le formulaire de connexion etait
 * limite ; ce code pouvait etre essaye sans fin par un compte deja connecte.
 */
@DisplayName("Essais rates sur un code d'acces")
class LimiteurTentativesServiceTest {

    /** Une horloge que le test fait avancer a la main, pour ne pas attendre quinze minutes. */
    private static final class HorlogeReglable extends Clock {
        private Instant instant = Instant.parse("2026-12-21T08:00:00Z");

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }

        void avancerDe(Duration duree) { instant = instant.plus(duree); }
    }

    private final HorlogeReglable horloge = new HorlogeReglable();
    private final LimiteurTentativesService limiteur = new LimiteurTentativesService(horloge);

    private static final String CLE = "ajout-profil:parent@example.com";

    @Nested
    @DisplayName("Le seuil")
    class Seuil {

        @Test
        @DisplayName("quatre essais rates laissent encore essayer")
        void quatreEssaisRatesLaissentEncoreEssayer() {
            for (int i = 0; i < 4; i++) limiteur.enregistrerEchec(CLE);

            assertFalse(limiteur.estVerrouille(CLE),
                    "un parent qui se trompe quatre fois doit pouvoir tenter la cinquieme");
        }

        @Test
        @DisplayName("le cinquieme ferme la porte")
        void leCinquiemeFermeLaPorte() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);

            assertTrue(limiteur.estVerrouille(CLE));
        }

        /**
         * Le message affiche au parent reprend ce nombre. « Reessayez dans 0 minute » se
         * lirait comme « vous pouvez reessayer », alors que la porte est fermee.
         */
        @Test
        @DisplayName("l'attente annoncee n'est jamais nulle quand c'est ferme")
        void lAttenteAnnonceeNEstJamaisNulle() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);
            assertEquals(15, limiteur.minutesAvantReessai(CLE));

            horloge.avancerDe(Duration.ofSeconds(14 * 60 + 30));
            assertEquals(1, limiteur.minutesAvantReessai(CLE),
                    "trente secondes restantes doivent s'annoncer « 1 minute », pas « 0 »");
        }
    }

    @Nested
    @DisplayName("La reouverture")
    class Reouverture {

        @Test
        @DisplayName("la porte se rouvre apres quinze minutes")
        void laPorteSeRouvreApresQuinzeMinutes() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);

            horloge.avancerDe(Duration.ofMinutes(15));
            assertFalse(limiteur.estVerrouille(CLE));
            assertEquals(0, limiteur.minutesAvantReessai(CLE));
        }

        /**
         * A la reouverture le parent repart avec cinq essais entiers, et non refermee au
         * premier faux pas. La personne qui se trompe reellement ne doit pas etre punie deux
         * fois — c'est le comportement du blocage de connexion.
         */
        @Test
        @DisplayName("a la reouverture, cinq essais entiers et non un seul")
        void aLaReouvertureCinqEssaisEntiers() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);
            horloge.avancerDe(Duration.ofMinutes(16));

            limiteur.enregistrerEchec(CLE);
            assertFalse(limiteur.estVerrouille(CLE),
                    "le premier essai suivant la reouverture ne doit pas refermer la porte");
        }

        /** Insister pendant le verrou ne doit pas rallonger la peine indefiniment. */
        @Test
        @DisplayName("insister pendant le verrou ne le prolonge pas")
        void insisterPendantLeVerrouNeLeProlongePas() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);

            horloge.avancerDe(Duration.ofMinutes(10));
            for (int i = 0; i < 20; i++) limiteur.enregistrerEchec(CLE);

            assertEquals(5, limiteur.minutesAvantReessai(CLE),
                    "il devait rester cinq minutes, et vingt essais n'y changent rien");
        }
    }

    @Nested
    @DisplayName("L'oubli des maladresses")
    class Oubli {

        /**
         * Le defaut que ce test tient. Sans peremption, les essais rates s'additionnaient
         * pour toujours : un parent qui se trompe quatre fois en novembre se serait retrouve
         * verrouille des son premier essai de mars, sans comprendre pourquoi. Le compteur
         * mesure une attaque, pas une maladresse etalee sur des mois.
         */
        @Test
        @DisplayName("quatre essais rates s'oublient apres le delai")
        void quatreEssaisRatesSOublient() {
            for (int i = 0; i < 4; i++) limiteur.enregistrerEchec(CLE);

            horloge.avancerDe(Duration.ofMinutes(16));
            limiteur.enregistrerEchec(CLE);

            assertFalse(limiteur.estVerrouille(CLE),
                    "ce cinquieme essai arrive bien apres les quatre autres : il repart de zero");
        }

        @Test
        @DisplayName("des essais rapproches comptent bien ensemble")
        void desEssaisRapprochesComptentEnsemble() {
            for (int i = 0; i < 4; i++) {
                limiteur.enregistrerEchec(CLE);
                horloge.avancerDe(Duration.ofMinutes(2));
            }
            limiteur.enregistrerEchec(CLE);

            assertTrue(limiteur.estVerrouille(CLE),
                    "cinq essais en huit minutes, c'est exactement ce qu'il faut arreter");
        }
    }

    @Nested
    @DisplayName("Ce qui ne doit pas deborder")
    class Cloisons {

        @Test
        @DisplayName("une reussite efface le compte")
        void uneReussiteEffaceLeCompte() {
            for (int i = 0; i < 4; i++) limiteur.enregistrerEchec(CLE);
            limiteur.reinitialiser(CLE);

            limiteur.enregistrerEchec(CLE);
            assertFalse(limiteur.estVerrouille(CLE),
                    "les essais rates d'avant un rattachement reussi ne doivent suivre personne");
        }

        /** Un parent verrouille ne doit pas fermer la porte des autres parents. */
        @Test
        @DisplayName("le verrou d'un compte n'atteint pas les autres")
        void leVerrouDUnCompteNAtteintPasLesAutres() {
            for (int i = 0; i < 5; i++) limiteur.enregistrerEchec(CLE);

            assertTrue(limiteur.estVerrouille(CLE));
            assertFalse(limiteur.estVerrouille("ajout-profil:autre@example.com"),
                    "chaque compte a son propre compteur");
        }

        @Test
        @DisplayName("une cle jamais vue n'est pas verrouillee")
        void uneCleJamaisVueNEstPasVerrouillee() {
            assertFalse(limiteur.estVerrouille("ajout-profil:inconnu@example.com"));
            assertEquals(0, limiteur.minutesAvantReessai("ajout-profil:inconnu@example.com"));
        }
    }
}
