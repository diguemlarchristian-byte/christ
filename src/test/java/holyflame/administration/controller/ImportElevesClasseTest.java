package holyflame.administration.controller;

import holyflame.administration.model.Classe;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le rapprochement entre la classe ecrite dans un fichier Excel et les classes de l'ecole.
 *
 * C'est le point ou l'import d'eleves echouait : le modele livre proposait « 6eme A » en
 * exemple, l'ecole avait « 6ème A », et la secretaire recevait « classe introuvable » sans
 * savoir quoi corriger. Les tests ci-dessous tiennent les trois pieges du rapprochement :
 * l'orthographe, l'annee scolaire, et les espaces qu'on ne voit pas.
 */
@DisplayName("Import d'eleves : retrouver la classe")
class ImportElevesClasseTest {

    private final SecretariatController controleur = new SecretariatController();

    private Classe classe(Long id, String nom, String annee) {
        Classe c = new Classe();
        c.setId(id);
        c.setNom(nom);
        c.setAnneeScolaire(annee);
        c.setEtablissementId(1L);
        return c;
    }

    @Nested
    @DisplayName("L'orthographe du nom")
    class Orthographe {

        /**
         * Le cas qui bloquait reellement une ecole. Le rapprochement doit se faire dans le
         * logiciel et non dans la base : MySQL rapproche « eme » de « ème » grace a sa
         * collation, H2 — celui de la version installee sur un poste de secretariat — ne le
         * fait pas. Sans ce test, le meme fichier passerait en ligne et serait refuse au
         * secretariat, et personne ne comprendrait pourquoi.
         */
        @Test
        @DisplayName("les accents manquants n'empechent pas de retrouver la classe")
        void lesAccentsManquantsNEmpechentPas() {
            List<Classe> classes = List.of(classe(1L, "6ème A", "2025-2026"));

            List<Classe> trouvees = controleur.classesCorrespondantes("6eme A", classes, "2025-2026");
            assertEquals(1, trouvees.size(), "« 6eme A » doit retrouver « 6ème A »");
            assertEquals(1L, trouvees.get(0).getId());
        }

        @Test
        @DisplayName("la casse et les espaces superflus non plus")
        void laCasseEtLesEspacesNonPlus() {
            List<Classe> classes = List.of(classe(1L, "6ème A", "2025-2026"));

            for (String saisi : new String[] { "6EME A", "6emeA", "  6ème   a  ", "6ÈME-A" }) {
                assertEquals(1, controleur.classesCorrespondantes(saisi, classes, "2025-2026").size(),
                        "« " + saisi + " » doit retrouver « 6ème A »");
            }
        }

        /**
         * Le rapprochement doit rester strict sur le reste du nom. « 3eme » et « 3ème A » sont
         * deux choses differentes, et deviner que l'un designe l'autre rattacherait des eleves
         * a une classe que personne n'a demandee.
         */
        @Test
        @DisplayName("un nom incomplet ne designe aucune classe")
        void unNomIncompletNeDesigneAucuneClasse() {
            List<Classe> classes = List.of(classe(1L, "3ème A", "2025-2026"), classe(2L, "3ème B", "2025-2026"));

            assertTrue(controleur.classesCorrespondantes("3eme", classes, "2025-2026").isEmpty(),
                    "« 3eme » ne doit pas choisir entre « 3ème A » et « 3ème B »");
        }

        @Test
        @DisplayName("une cellule vide ne designe aucune classe")
        void uneCelluleVideNeDesigneAucuneClasse() {
            List<Classe> classes = List.of(classe(1L, "6ème A", "2025-2026"));

            assertTrue(controleur.classesCorrespondantes("", classes, "2025-2026").isEmpty());
            assertTrue(controleur.classesCorrespondantes(null, classes, "2025-2026").isEmpty());
            assertTrue(controleur.classesCorrespondantes("   ", classes, "2025-2026").isEmpty());
        }
    }

    @Nested
    @DisplayName("L'annee scolaire")
    class AnneeScolaire {

        /**
         * Un nom de classe se reconduit chaque annee : « 6ème A » existe en 2025-2026 et en
         * 2026-2027. L'ancienne requete demandait une seule classe par nom et par
         * etablissement ; avec deux resultats elle levait une exception, que l'import
         * rattrapait en affichant « Fichier illisible. Utilisez un fichier Excel valide ».
         * Le fichier n'avait rien, et le message envoyait l'ecole chercher au mauvais endroit.
         */
        @Test
        @DisplayName("le meme nom sur deux annees ne fait plus echouer l'import")
        void leMemeNomSurDeuxAnneesNeFaitPlusEchouer() {
            List<Classe> classes = List.of(
                    classe(1L, "6ème A", "2025-2026"),
                    classe(16L, "6ème A", "2026-2027"));

            List<Classe> trouvees = controleur.classesCorrespondantes("6eme A", classes, "2026-2027");
            assertEquals(1, trouvees.size(), "l'annee active doit trancher");
            assertEquals(16L, trouvees.get(0).getId(),
                    "les nouveaux eleves doivent entrer dans la classe de l'annee en cours, "
                    + "pas dans celle de l'an dernier");
        }

        /**
         * Deux classes de meme nom dans la meme annee, c'est une erreur de saisie de l'ecole.
         * En choisir une au hasard rattacherait des eleves a la mauvaise, et personne ne s'en
         * apercevrait avant les bulletins.
         */
        @Test
        @DisplayName("deux classes de meme nom la meme annee sont signalees, pas departagees")
        void deuxClassesDeMemeNomLaMemeAnneeSontSignalees() {
            List<Classe> classes = List.of(
                    classe(29L, "6ème A", "2026-2027"),
                    classe(31L, "6ème A", "2026-2027"));

            assertEquals(2, controleur.classesCorrespondantes("6eme A", classes, "2026-2027").size(),
                    "l'import doit pouvoir dire que le nom est ambigu au lieu de choisir");
        }

        @Test
        @DisplayName("sans classe dans l'annee active, celles des autres annees restent proposees")
        void sansClasseDansLAnneeActiveLesAutresRestentProposees() {
            List<Classe> classes = List.of(classe(1L, "6ème A", "2025-2026"));

            List<Classe> trouvees = controleur.classesCorrespondantes("6eme A", classes, "2026-2027");
            assertEquals(1, trouvees.size(),
                    "une ecole qui n'a pas encore ouvert l'annee suivante doit pouvoir importer");
        }
    }

    @Nested
    @DisplayName("Les espaces qu'on ne voit pas")
    class EspacesInvisibles {

        /**
         * Un copier-coller depuis un site ou un PDF ramene des espaces insecables. Ils ne se
         * voient pas a l'ecran, et la cellule parait identique a celle d'a cote.
         */
        @Test
        @DisplayName("un espace insecable est ramene a un espace ordinaire")
        void unEspaceInsecableEstRamene() {
            assertEquals("6eme A", SecretariatController.nettoyerTexteImporte("6eme\u00A0A"));
            assertEquals("6eme A", SecretariatController.nettoyerTexteImporte("6eme\u202FA"));
            assertEquals("6eme A", SecretariatController.nettoyerTexteImporte("  6eme   A  "));
        }

        @Test
        @DisplayName("une cellule qui ne contient que des espaces est vide")
        void uneCelluleQuiNeContientQueDesEspacesEstVide() {
            assertNull(SecretariatController.nettoyerTexteImporte("   "));
            assertNull(SecretariatController.nettoyerTexteImporte("\u00A0"));
            assertNull(SecretariatController.nettoyerTexteImporte(null));
        }

        @Test
        @DisplayName("un nom colle avec un espace insecable retrouve quand meme sa classe")
        void unNomColleAvecUnEspaceInsecableRetrouveSaClasse() {
            List<Classe> classes = List.of(classe(1L, "6ème A", "2025-2026"));
            String saisi = SecretariatController.nettoyerTexteImporte("6eme\u00A0A");

            assertEquals(1, controleur.classesCorrespondantes(saisi, classes, "2025-2026").size());
        }
    }
}
