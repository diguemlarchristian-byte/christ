package holyflame.administration.service;

import holyflame.administration.model.Note;
import holyflame.administration.model.PublicationNotes;
import holyflame.administration.repository.PublicationNotesRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * La decision de l'administration de montrer aux parents les notes d'une evaluation.
 *
 * {@code Note.statut} vaut « PUBLIE » des la construction de l'objet : toute note saisie
 * partait chez les parents sur-le-champ. L'etablissement demandait l'inverse — choisir
 * lui-meme quand une evaluation sort, devoir par devoir.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Publication des notes aux parents")
class PublicationNotesServiceTest {

    private static final Long ETAB = 1L;
    private static final Long CLASSE = 42L;
    private static final String ANNEE = "2026-2027";

    @Mock private PublicationNotesRepository publicationRepository;
    @InjectMocks private PublicationNotesService service;

    private PublicationNotes ligne(Integer trimestre, String type, boolean publie) {
        PublicationNotes p = new PublicationNotes(ETAB, CLASSE, trimestre, type, ANNEE);
        p.setPublie(publie);
        return p;
    }

    private Note note(Integer trimestre, String type, String statut) {
        Note n = new Note();
        n.setTrimestre(trimestre);
        n.setType(type);
        n.setStatut(statut);
        return n;
    }

    @Nested
    @DisplayName("Par defaut, rien n'est publie")
    class ParDefaut {

        /**
         * Le point central de la demande. Une ecole deja en service qui n'a jamais ouvert
         * l'ecran de publication ne doit rien laisser passer — pas l'inverse.
         */
        @Test
        @DisplayName("sans ligne en base, l'evaluation n'est pas publiee")
        void sansLigneEnBaseLEvaluationNEstPasPubliee() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                    ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE))
                .thenReturn(Optional.empty());

            assertFalse(service.estPublie(ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE));
        }

        /**
         * Un eleve pas encore affecte a une classe, un etablissement non resolu : le service
         * doit refuser sans interroger la base, jamais autoriser par defaut.
         */
        @Test
        @DisplayName("refuse sans toucher la base quand une clef manque")
        void refuseSansToucherLaBaseQuandUneClefManque() {
            assertFalse(service.estPublie(null, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE));
            assertFalse(service.estPublie(ETAB, null, 1, Note.TYPE_DEVOIR, ANNEE));
            assertFalse(service.estPublie(ETAB, CLASSE, null, Note.TYPE_DEVOIR, ANNEE));
            assertFalse(service.estPublie(ETAB, CLASSE, 1, null, ANNEE));
            assertFalse(service.estPublie(ETAB, CLASSE, 1, Note.TYPE_DEVOIR, null));

            assertTrue(service.typesPublies(ETAB, null, 1, ANNEE).isEmpty());
            verifyNoInteractions(publicationRepository);
        }

        /**
         * L'ecran affiche six boutons, meme la premiere fois. Il n'a pas a savoir lesquels
         * ont deja une ligne en base.
         */
        @Test
        @DisplayName("l'ecran recoit les six types, tous a faux")
        void lEcranRecoitLesSixTypesTousAFaux() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE))
                .thenReturn(List.of());

            Map<String, Boolean> etats = service.etatParType(ETAB, CLASSE, 1, ANNEE);

            assertEquals(6, etats.size());
            assertEquals(PublicationNotesService.TYPES.keySet(), etats.keySet(),
                "les memes types, dans le meme ordre que l'ecran de saisie");
            assertTrue(etats.values().stream().noneMatch(Boolean::booleanValue));
        }

        @Test
        @DisplayName("sans classe choisie, l'ecran reste a faux sans requete")
        void sansClasseChoisieLEcranResteAFauxSansRequete() {
            Map<String, Boolean> etats = service.etatParType(ETAB, null, 1, ANNEE);

            assertEquals(6, etats.size());
            assertTrue(etats.values().stream().noneMatch(Boolean::booleanValue));
            verifyNoInteractions(publicationRepository);
        }
    }

    @Nested
    @DisplayName("Publication evaluation par evaluation")
    class EvaluationParEvaluation {

        /**
         * La demande est precise : « telle note pour le devoir, telle note pour le deuxieme
         * devoir, telle note pour la composition ». Publier le devoir 1 ne doit rien ouvrir
         * d'autre.
         */
        @Test
        @DisplayName("publier le devoir 1 ne publie pas l'examen")
        void publierLeDevoirUnNePubliePasLExamen() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE))
                .thenReturn(List.of(ligne(1, Note.TYPE_DEVOIR, true)));

            Map<String, Boolean> etats = service.etatParType(ETAB, CLASSE, 1, ANNEE);

            assertTrue(etats.get(Note.TYPE_DEVOIR));
            assertFalse(etats.get(Note.TYPE_EXAMEN));
            assertFalse(etats.get(Note.TYPE_DEVOIR2));
        }

        /**
         * Une ligne existe mais a ete remise a faux : c'est un retrait explicite, il doit
         * fermer la note aussi surement qu'une absence de ligne.
         */
        @Test
        @DisplayName("une ligne remise a faux ferme la note")
        void uneLigneRemiseAFauxFermeLaNote() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE))
                .thenReturn(List.of(ligne(1, Note.TYPE_DEVOIR, false)));

            assertTrue(service.typesPublies(ETAB, CLASSE, 1, ANNEE).isEmpty());
        }

        /**
         * Le reglage est par trimestre : publier les devoirs du premier ne doit rien
         * decider du deuxieme, qui n'est pas encore corrige.
         */
        @Test
        @DisplayName("un trimestre publie n'ouvre pas le suivant")
        void unTrimestrePublieNOuvrePasLeSuivant() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 2, ANNEE))
                .thenReturn(List.of());

            assertTrue(service.typesPublies(ETAB, CLASSE, 2, ANNEE).isEmpty());
        }

        @Test
        @DisplayName("le premier basculement cree la ligne et publie")
        void lePremierBasculementCreeLaLigneEtPublie() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                    ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE))
                .thenReturn(Optional.empty());

            boolean publie = service.basculer(ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE, 7L);

            assertTrue(publie);
            ArgumentCaptor<PublicationNotes> capture = ArgumentCaptor.forClass(PublicationNotes.class);
            verify(publicationRepository).save(capture.capture());
            PublicationNotes enregistree = capture.getValue();
            assertTrue(enregistree.isPublie());
            assertEquals(ETAB, enregistree.getEtablissementId());
            assertEquals(CLASSE, enregistree.getClasseId());
            assertEquals(Note.TYPE_DEVOIR, enregistree.getTypeEvaluation());
            assertEquals(7L, enregistree.getChangeParId(),
                "retirer une note deja vue ne doit pas etre anonyme");
        }

        @Test
        @DisplayName("un second basculement retire la note aux parents")
        void unSecondBasculementRetireLaNoteAuxParents() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                    ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE))
                .thenReturn(Optional.of(ligne(1, Note.TYPE_DEVOIR, true)));

            assertFalse(service.basculer(ETAB, CLASSE, 1, Note.TYPE_DEVOIR, ANNEE, 7L));
        }

        /**
         * Les notes anciennes portent « DEVOIR 1 » ou « devoir2 » selon l'ecran qui les a
         * saisies. Une publication enregistree sous une forme et lue sous une autre serait
         * invisible : le service normalise des l'entree.
         */
        @Test
        @DisplayName("normalise le type avant de chercher et d'enregistrer")
        void normaliseLeTypeAvantDeChercherEtDEnregistrer() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                    ETAB, CLASSE, 1, Note.TYPE_DEVOIR2, ANNEE))
                .thenReturn(Optional.empty());

            service.basculer(ETAB, CLASSE, 1, "Devoir 2", ANNEE, 7L);

            ArgumentCaptor<PublicationNotes> capture = ArgumentCaptor.forClass(PublicationNotes.class);
            verify(publicationRepository).save(capture.capture());
            assertEquals(Note.TYPE_DEVOIR2, capture.getValue().getTypeEvaluation());
        }
    }

    @Nested
    @DisplayName("Ce que le parent voit")
    class CeQueLeParentVoit {

        /**
         * Les deux conditions, jamais une seule : l'enseignant a saisi la note ET
         * l'administration a publie son type.
         */
        @Test
        @DisplayName("ne laisse passer que les types publies")
        void neLaissePasserQueLesTypesPublies() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE))
                .thenReturn(List.of(ligne(1, Note.TYPE_DEVOIR, true)));

            Note devoir = note(1, Note.TYPE_DEVOIR, "PUBLIE");
            Note examen = note(1, Note.TYPE_EXAMEN, "PUBLIE");

            List<Note> visibles = service.notesVisiblesParLeParent(
                List.of(devoir, examen), ETAB, CLASSE, ANNEE);

            assertEquals(List.of(devoir), visibles);
        }

        /**
         * Un brouillon d'enseignant ne doit pas sortir, meme si l'administration a publie
         * le type : la saisie peut etre a moitie faite.
         */
        @Test
        @DisplayName("un brouillon d'enseignant reste invisible malgre la publication")
        void unBrouillonDEnseignantResteInvisibleMalgreLaPublication() {
            List<Note> visibles = service.notesVisiblesParLeParent(
                List.of(note(1, Note.TYPE_DEVOIR, "BROUILLON")), ETAB, CLASSE, ANNEE);

            assertTrue(visibles.isEmpty());
            // Le filtre sur le statut passe avant la publication : un brouillon est ecarte
            // sans meme consulter la decision de l'administration.
            verifyNoInteractions(publicationRepository);
        }

        /**
         * Une note sans trimestre ne peut etre rattachee a aucune decision de publication.
         * Dans le doute elle reste fermee, pas ouverte.
         */
        @Test
        @DisplayName("une note sans trimestre reste fermee")
        void uneNoteSansTrimestreResteFermee() {
            List<Note> visibles = service.notesVisiblesParLeParent(
                List.of(note(null, Note.TYPE_DEVOIR, "PUBLIE")), ETAB, CLASSE, ANNEE);

            assertTrue(visibles.isEmpty());
            verifyNoInteractions(publicationRepository);
        }

        /**
         * Le portail d'un parent affiche des dizaines de notes. Une requete par note
         * mettrait la page a genoux : le service regroupe par trimestre.
         */
        @Test
        @DisplayName("n'interroge la base qu'une fois par trimestre")
        void nInterrogeLaBaseQuUneFoisParTrimestre() {
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE))
                .thenReturn(List.of(ligne(1, Note.TYPE_DEVOIR, true)));
            when(publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 2, ANNEE))
                .thenReturn(List.of());

            List<Note> notes = List.of(
                note(1, Note.TYPE_DEVOIR, "PUBLIE"),
                note(1, Note.TYPE_DEVOIR, "PUBLIE"),
                note(1, Note.TYPE_EXAMEN, "PUBLIE"),
                note(2, Note.TYPE_DEVOIR, "PUBLIE"),
                note(2, Note.TYPE_EXAMEN, "PUBLIE"));

            assertEquals(2, service.notesVisiblesParLeParent(notes, ETAB, CLASSE, ANNEE).size());

            verify(publicationRepository, times(1))
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 1, ANNEE);
            verify(publicationRepository, times(1))
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 2, ANNEE);
        }

        @Test
        @DisplayName("une liste vide ne declenche aucune requete")
        void uneListeVideNeDeclencheAucuneRequete() {
            assertTrue(service.notesVisiblesParLeParent(List.of(), ETAB, CLASSE, ANNEE).isEmpty());
            assertTrue(service.notesVisiblesParLeParent(null, ETAB, CLASSE, ANNEE).isEmpty());
            verifyNoInteractions(publicationRepository);
        }

        /**
         * Les notes d'un enfant pas encore affecte a une classe : rien ne peut etre publie,
         * donc rien ne sort.
         */
        @Test
        @DisplayName("un enfant sans classe ne voit aucune note")
        void unEnfantSansClasseNeVoitAucuneNote() {
            List<Note> visibles = service.notesVisiblesParLeParent(
                List.of(note(1, Note.TYPE_DEVOIR, "PUBLIE")), ETAB, null, ANNEE);

            assertTrue(visibles.isEmpty());
        }
    }

    @Nested
    @DisplayName("Les libelles lus par le personnel")
    class Libelles {

        /**
         * Une ecole qui publie « Devoir 2 » doit retrouver le mot qu'elle a choisi en
         * saisissant la note, pas un code technique.
         */
        @Test
        @DisplayName("traduit les codes en mots de l'ecran de saisie")
        void traduitLesCodesEnMotsDeLEcranDeSaisie() {
            assertEquals("Devoir 1", service.libelle(Note.TYPE_DEVOIR));
            assertEquals("Devoir 2", service.libelle("devoir 2"));
            assertEquals("Examen", service.libelle(Note.TYPE_EXAMEN));
            assertEquals("Travaux pratiques", service.libelle(Note.TYPE_TP));
        }

        /** Un type inconnu doit s'afficher tel quel plutot que de disparaitre. */
        @Test
        @DisplayName("laisse passer un type inconnu sans le perdre")
        void laissePasserUnTypeInconnuSansLePerdre() {
            assertEquals("ORAL", service.libelle("ORAL"));
        }

        /**
         * Les six types du reglage doivent etre exactement ceux que Note sait porter :
         * un type saisissable mais non publiable resterait invisible pour toujours.
         */
        @Test
        @DisplayName("couvre tous les types qu'une note peut porter")
        void couvreTousLesTypesQuUneNotePeutPorter() {
            Set<String> reglables = PublicationNotesService.TYPES.keySet();

            assertEquals(
                Set.of(Note.TYPE_DEVOIR, Note.TYPE_DEVOIR2, Note.TYPE_DEVOIR3,
                       Note.TYPE_EXAMEN, Note.TYPE_PARTICIPATION, Note.TYPE_TP),
                Set.copyOf(reglables));
        }
    }
}
