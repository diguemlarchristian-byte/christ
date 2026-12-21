package holyflame.administration.service;

import holyflame.administration.model.PublicationBulletin;
import holyflame.administration.repository.PublicationBulletinRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * La decision de l'ecole de rendre un bulletin visible aux parents.
 *
 * Les parents ont la fonctionnalite BULLETINS par defaut et un lien vers /bulletins/{eleve}
 * depuis leur portail : ils pouvaient donc ouvrir le bulletin de leur enfant a tout instant,
 * y compris en pleine saisie des notes, avec des matieres manquantes et une moyenne qui
 * changeait d'un jour a l'autre. Ces tests tiennent la nouvelle regle.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Publication des bulletins aux parents")
class PublicationBulletinServiceTest {

    private static final Long ETAB = 1L;
    private static final Long CLASSE = 42L;
    private static final String ANNEE = "2026-2027";

    @Mock private PublicationBulletinRepository publicationRepository;
    @InjectMocks private PublicationBulletinService service;

    private PublicationBulletin ligne(Integer trimestre, boolean publie) {
        PublicationBulletin p = new PublicationBulletin(ETAB, CLASSE, trimestre, ANNEE);
        p.setPublie(publie);
        return p;
    }

    @Nested
    @DisplayName("Ce que voit le parent")
    class CeQueVoitLeParent {

        /**
         * Le defaut, et le plus important de ces tests. Une ecole qui n'a jamais ouvert ce
         * reglage garde ses bulletins fermes. Le defaut prudent est celui qui ne montre
         * rien : un bulletin montre trop tot ne se reprend pas.
         */
        @Test
        @DisplayName("sans decision de l'ecole, le bulletin reste ferme")
        void sansDecisionDeLEcoleLeBulletinResteFerme() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 1, ANNEE)).thenReturn(Optional.empty());

            assertFalse(service.estPublie(ETAB, CLASSE, 1, ANNEE));
        }

        @Test
        @DisplayName("une fois publie, le parent peut l'ouvrir")
        void uneFoisPublieLeParentPeutLOuvrir() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 2, ANNEE)).thenReturn(Optional.of(ligne(2, true)));

            assertTrue(service.estPublie(ETAB, CLASSE, 2, ANNEE));
        }

        /**
         * La depublication doit refermer, et non laisser la ligne ouverte. Une ecole qui
         * decouvre une erreur de note apres coup compte dessus.
         */
        @Test
        @DisplayName("une depublication referme vraiment")
        void uneDepublicationRefermeVraiment() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 1, ANNEE)).thenReturn(Optional.of(ligne(1, false)));

            assertFalse(service.estPublie(ETAB, CLASSE, 1, ANNEE));
        }

        /**
         * Un eleve sans classe n'a pas de bulletin publiable. La reponse est non, et la base
         * n'est meme pas interrogee — une requete avec un identifiant nul ne veut rien dire.
         */
        @Test
        @DisplayName("un eleve sans classe n'a pas de bulletin visible")
        void unEleveSansClasseNAPasDeBulletinVisible() {
            assertFalse(service.estPublie(ETAB, null, 1, ANNEE));
            assertFalse(service.estPublie(null, CLASSE, 1, ANNEE));
            assertFalse(service.estPublie(ETAB, CLASSE, null, ANNEE));
            assertFalse(service.estPublie(ETAB, CLASSE, 1, null));

            verifyNoInteractions(publicationRepository);
        }

        /**
         * La cloison entre ecoles. L'identifiant d'etablissement doit figurer dans la
         * requete : sans lui, une ecole lirait la decision d'une autre, et deux ecoles de la
         * plateforme ayant une classe « 6eme A » se marcheraient dessus.
         */
        @Test
        @DisplayName("la decision est cherchee dans la bonne ecole")
        void laDecisionEstChercheeDansLaBonneEcole() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 3, ANNEE)).thenReturn(Optional.empty());

            service.estPublie(ETAB, CLASSE, 3, ANNEE);

            verify(publicationRepository)
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(ETAB, CLASSE, 3, ANNEE);
        }
    }

    @Nested
    @DisplayName("Le bouton de l'ecole")
    class LeBoutonDeLEcole {

        /**
         * La ligne n'existe pas tant que l'ecole n'a rien decide : une ecole de vingt classes
         * n'a pas besoin de soixante lignes decrivant l'etat par defaut. Le premier clic la cree.
         */
        @Test
        @DisplayName("le premier clic cree la decision et publie")
        void lePremierClicCreeLaDecisionEtPublie() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 1, ANNEE)).thenReturn(Optional.empty());

            boolean publieMaintenant = service.basculer(ETAB, CLASSE, 1, ANNEE, 7L);

            assertTrue(publieMaintenant, "le premier clic doit publier, pas depublier");
            ArgumentCaptor<PublicationBulletin> enregistree = ArgumentCaptor.forClass(PublicationBulletin.class);
            verify(publicationRepository).save(enregistree.capture());
            assertTrue(enregistree.getValue().isPublie());
            assertEquals(ETAB, enregistree.getValue().getEtablissementId());
            assertEquals(CLASSE, enregistree.getValue().getClasseId());
            assertEquals(1, enregistree.getValue().getTrimestre());
            assertEquals(ANNEE, enregistree.getValue().getAnneeScolaire());
        }

        @Test
        @DisplayName("un second clic retire l'acces aux parents")
        void unSecondClicRetireLAccesAuxParents() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 1, ANNEE)).thenReturn(Optional.of(ligne(1, true)));

            assertFalse(service.basculer(ETAB, CLASSE, 1, ANNEE, 7L));
        }

        /**
         * Retirer un bulletin deja vu par les parents est une decision lourde. Elle ne doit
         * pas etre anonyme : l'ecole doit pouvoir dire qui l'a prise et quand.
         */
        @Test
        @DisplayName("la decision n'est jamais anonyme")
        void laDecisionNEstJamaisAnonyme() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    ETAB, CLASSE, 2, ANNEE)).thenReturn(Optional.empty());

            service.basculer(ETAB, CLASSE, 2, ANNEE, 99L);

            ArgumentCaptor<PublicationBulletin> enregistree = ArgumentCaptor.forClass(PublicationBulletin.class);
            verify(publicationRepository).save(enregistree.capture());
            assertEquals(99L, enregistree.getValue().getChangeParId());
            assertNotNull(enregistree.getValue().getChangeAt(), "la date du changement doit etre horodatee");
        }
    }

    @Nested
    @DisplayName("Ce qu'affiche l'ecran")
    class CeQuAfficheLEcran {

        /**
         * Toujours les trois trimestres, meme ceux sans ligne en base : l'ecran affiche trois
         * boutons et n'a pas a savoir lesquels ont deja ete touches.
         */
        @Test
        @DisplayName("les trois trimestres sont toujours presents")
        void lesTroisTrimestresSontToujoursPresents() {
            when(publicationRepository.findByEtablissementIdAndClasseIdAndAnneeScolaire(ETAB, CLASSE, ANNEE))
                .thenReturn(List.of(ligne(1, true)));

            Map<Integer, Boolean> etats = service.etatParTrimestre(ETAB, CLASSE, ANNEE);

            assertEquals(List.of(1, 2, 3), List.copyOf(etats.keySet()),
                "les trois trimestres, dans l'ordre ou l'ecole les publiera");
            assertTrue(etats.get(1));
            assertFalse(etats.get(2), "un trimestre sans ligne vaut « pas publie »");
            assertFalse(etats.get(3));
        }

        @Test
        @DisplayName("sans classe choisie, l'ecran ne reclame rien a la base")
        void sansClasseChoisieLEcranNeReclameRien() {
            Map<Integer, Boolean> etats = service.etatParTrimestre(ETAB, null, ANNEE);

            assertEquals(3, etats.size(), "les trois boutons s'affichent quand meme, tous fermes");
            assertTrue(etats.values().stream().noneMatch(Boolean::booleanValue));
            verifyNoInteractions(publicationRepository);
        }

        /**
         * Un trimestre hors 1-3 en base — une donnee ancienne ou une saisie directe — ne doit
         * pas ajouter une quatrieme colonne a l'ecran.
         */
        @Test
        @DisplayName("un trimestre inattendu en base n'invente pas de colonne")
        void unTrimestreInattenduNInventePasDeColonne() {
            PublicationBulletin aberrante = new PublicationBulletin(ETAB, CLASSE, 7, ANNEE);
            aberrante.setPublie(true);
            when(publicationRepository.findByEtablissementIdAndClasseIdAndAnneeScolaire(ETAB, CLASSE, ANNEE))
                .thenReturn(List.of(aberrante));

            Map<Integer, Boolean> etats = service.etatParTrimestre(ETAB, CLASSE, ANNEE);

            assertEquals(3, etats.size());
            assertTrue(etats.values().stream().noneMatch(Boolean::booleanValue));
        }
    }
}
