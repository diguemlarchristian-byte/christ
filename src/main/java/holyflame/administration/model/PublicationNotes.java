package holyflame.administration.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * La decision de l'administration de montrer aux parents les notes d'une evaluation.
 *
 * {@code Note.statut} vaut « PUBLIE » des la creation de l'objet : toute note saisie
 * devenait donc visible des parents immediatement, sans que personne ne l'ait decide.
 * C'est precisement ce que les etablissements refusaient — ils voulaient choisir le
 * moment, evaluation par evaluation.
 *
 * Ce reglage est volontairement separe de {@code Note.statut}, qui reste l'etat de
 * travail de l'enseignant (brouillon ou saisi). Ce sont deux axes differents : un
 * enseignant decide qu'une note est saisie, l'administration decide qu'elle est montree.
 * Les confondre reviendrait a laisser l'enseignant publier aux familles, et surtout
 * ferait disparaitre des bulletins les notes non publiees — le bulletin compte tout sauf
 * les brouillons, et l'ecole doit le voir complet avant de decider quoi montrer.
 *
 * Une ligne par classe, trimestre, type d'evaluation et annee scolaire. L'absence de
 * ligne vaut « pas publie » : une ecole qui n'a jamais touche au reglage ne montre rien.
 *
 * Meme forme que {@link PublicationBulletin}, deliberement : c'est la meme decision, prise
 * sur un autre objet, et deux ecrans qui se ressemblent s'apprennent une seule fois.
 */
@Entity
@Table(
    name = "publications_notes",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_publication_notes",
        columnNames = { "etablissement_id", "classe_id", "trimestre", "type_evaluation", "annee_scolaire" }))
public class PublicationNotes {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "etablissement_id", nullable = false)
    private Long etablissementId;

    @Column(name = "classe_id", nullable = false)
    private Long classeId;

    /** 1, 2 ou 3. */
    @Column(nullable = false)
    private Integer trimestre;

    /**
     * DEVOIR, DEVOIR2, DEVOIR3, EXAMEN, PARTICIPATION ou TP — les types de {@link Note},
     * sous leur forme normalisee.
     */
    @Column(name = "type_evaluation", nullable = false, length = 32)
    private String typeEvaluation;

    @Column(name = "annee_scolaire", nullable = false)
    private String anneeScolaire;

    /** Vrai quand les parents de cette classe voient les notes de cette evaluation. */
    @Column(nullable = false)
    private boolean publie;

    /** Date du dernier changement, publication comme retrait. */
    private LocalDateTime changeAt;

    /** Qui a decide : retirer une note deja vue ne doit pas etre anonyme. */
    private Long changeParId;

    public PublicationNotes() {}

    public PublicationNotes(Long etablissementId, Long classeId, Integer trimestre,
                            String typeEvaluation, String anneeScolaire) {
        this.etablissementId = etablissementId;
        this.classeId = classeId;
        this.trimestre = trimestre;
        this.typeEvaluation = typeEvaluation;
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
    public String getTypeEvaluation() { return typeEvaluation; }
    public void setTypeEvaluation(String typeEvaluation) { this.typeEvaluation = typeEvaluation; }
    public String getAnneeScolaire() { return anneeScolaire; }
    public void setAnneeScolaire(String anneeScolaire) { this.anneeScolaire = anneeScolaire; }
    public boolean isPublie() { return publie; }
    public void setPublie(boolean publie) { this.publie = publie; }
    public LocalDateTime getChangeAt() { return changeAt; }
    public void setChangeAt(LocalDateTime changeAt) { this.changeAt = changeAt; }
    public Long getChangeParId() { return changeParId; }
    public void setChangeParId(Long changeParId) { this.changeParId = changeParId; }
}
