package holyflame.administration.repository;

import holyflame.administration.model.PublicationBulletin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PublicationBulletinRepository extends JpaRepository<PublicationBulletin, Long> {

    /**
     * L'etat d'une classe pour un trimestre donne.
     *
     * L'etablissement figure dans la requete et non seulement la classe : c'est la cloison
     * entre ecoles, et la laisser de cote reviendrait a lire la decision d'une autre ecole.
     */
    Optional<PublicationBulletin> findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
        Long etablissementId, Long classeId, Integer trimestre, String anneeScolaire);

    /** Tous les etats d'une classe sur l'annee : de quoi afficher les trois trimestres d'un coup. */
    List<PublicationBulletin> findByEtablissementIdAndClasseIdAndAnneeScolaire(
        Long etablissementId, Long classeId, String anneeScolaire);

    /** Tous les etats de l'etablissement sur l'annee, pour une vue d'ensemble. */
    List<PublicationBulletin> findByEtablissementIdAndAnneeScolaire(
        Long etablissementId, String anneeScolaire);
}
