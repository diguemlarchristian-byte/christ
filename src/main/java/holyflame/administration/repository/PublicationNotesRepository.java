package holyflame.administration.repository;

import holyflame.administration.model.PublicationNotes;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PublicationNotesRepository extends JpaRepository<PublicationNotes, Long> {

    /**
     * L'etat d'une evaluation precise.
     *
     * L'etablissement figure dans la requete : c'est la cloison entre ecoles, et deux
     * ecoles de la plateforme ont tres bien pu nommer une classe « 6eme A » toutes les deux.
     */
    Optional<PublicationNotes> findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
        Long etablissementId, Long classeId, Integer trimestre, String typeEvaluation, String anneeScolaire);

    /**
     * Tous les types publies pour une classe et un trimestre.
     *
     * Charge en un seul appel : le portail parent doit filtrer des dizaines de notes, et une
     * requete par note ferait s'effondrer la page d'accueil d'un parent de trois enfants.
     */
    List<PublicationNotes> findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
        Long etablissementId, Long classeId, Integer trimestre, String anneeScolaire);

    /** Tous les etats d'une classe sur l'annee, tous trimestres confondus. */
    List<PublicationNotes> findByEtablissementIdAndClasseIdAndAnneeScolaire(
        Long etablissementId, Long classeId, String anneeScolaire);
}
