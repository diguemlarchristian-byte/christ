package holyflame.administration.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * La decision de l'ecole de rendre les bulletins d'une classe visibles aux parents.
 *
 * Il n'existe pas d'entite Bulletin : un bulletin est recalcule a la volee depuis les notes
 * a chaque affichage. Il n'y avait donc nulle part ou enregistrer « ce bulletin est
 * disponible », et les parents, qui ont la fonctionnalite BULLETINS par defaut et un lien
 * vers /bulletins/{eleve} depuis leur portail, pouvaient ouvrir le bulletin de leur enfant
 * a tout instant — y compris en pleine saisie des notes, avant tout conseil de classe, avec
 * des matieres manquantes et une moyenne qui changeait d'un jour a l'autre.
 *
 * Une ligne par classe, trimestre et annee scolaire. L'absence de ligne vaut « pas publie » :
 * une ecole qui n'a jamais touche a ce reglage garde ses bulletins fermes, ce qui est le sens
 * prudent par defaut.
 *
 * Le booleen est conserve plutot que de simplement supprimer la ligne : une ecole qui
 * depublie un bulletin — une erreur de note decouverte apres coup — doit laisser une trace
 * de qui l'a fait et quand.
 */
@Entity
@Table(
    name = "publications_bulletins",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_publication_bulletin",
        columnNames = { "etablissement_id", "classe_id", "trimestre", "annee_scolaire" }))
public class PublicationBulletin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "etablissement_id", nullable = false)
    private Long etablissementId;

    @Column(name = "classe_id", nullable = false)
    private Long classeId;

    /** 1, 2 ou 3 — le meme decoupage que les notes. */
    @Column(nullable = false)
    private Integer trimestre;

    @Column(name = "annee_scolaire", nullable = false)
    private String anneeScolaire;

    /** Vrai quand les parents de cette classe peuvent consulter le bulletin du trimestre. */
    @Column(nullable = false)
    private boolean publie;

    /** Date du dernier changement d'etat, publication comme depublication. */
    private LocalDateTime changeAt;

    /** Qui a decide. Affiche a l'ecole pour qu'une depublication ne soit pas anonyme. */
    private Long changeParId;

    public PublicationBulletin() {}

    public PublicationBulletin(Long etablissementId, Long classeId, Integer trimestre, String anneeScolaire) {
        this.etablissementId = etablissementId;
        this.classeId = classeId;
        this.trimestre = trimestre;
        this.anneeScolaire = anneeScolaire;
        this.publie = false;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getEtablissementId() { return etablissementId; }
    public void setEtablissementId(Long etablissementId) { this.etablissementId = etablissementId; }
    public Long getClasseId() { return classeId; }
    public void setClasseId(Long classeId) { this.classeId = classeId; }
    public Integer getTrimestre() { return trimestre; }
    public void setTrimestre(Integer trimestre) { this.trimestre = trimestre; }
    public String getAnneeScolaire() { return anneeScolaire; }
    public void setAnneeScolaire(String anneeScolaire) { this.anneeScolaire = anneeScolaire; }
    public boolean isPublie() { return publie; }
    public void setPublie(boolean publie) { this.publie = publie; }
    public LocalDateTime getChangeAt() { return changeAt; }
    public void setChangeAt(LocalDateTime changeAt) { this.changeAt = changeAt; }
    public Long getChangeParId() { return changeParId; }
    public void setChangeParId(Long changeParId) { this.changeParId = changeParId; }
}
