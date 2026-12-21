package holyflame.administration.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "devoirs")
public class Devoir {

    public static final String TYPE_DEVOIR = "DEVOIR";
    public static final String TYPE_EXERCICE = "EXERCICE";
    public static final String TYPE_TD = "TD";
    public static final String TYPE_TP = "TP";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titre;

    @Column(length = 3000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matiere_id")
    private Matiere matiere;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classe_id")
    private Classe classe;

    private Long enseignantId; // reference vers Utilisateur.id (compte ENSEIGNANT)

    private LocalDate datePublication;
    private LocalDate dateEcheance;

    private String priorite; // HAUTE, MOYENNE, BASSE
    private String statut;   // BROUILLON, PUBLIE

    /**
     * DEVOIR, EXERCICE, TD ou TP.
     *
     * Ce qu'un enseignant donne n'est pas toujours un devoir a la maison : les exercices,
     * les travaux diriges et les travaux pratiques se distinguaient jusqu'ici par le seul
     * titre, ce qui laissait aux parents une liste de libelles sans categorie.
     *
     * Null sur les lignes anterieures a ce champ : {@link #typeNormalise()} les traite
     * comme des devoirs, ce qu'elles etaient.
     */
    @Column(length = 32)
    private String type;

    private String pieceJointePath;
    private String pieceJointeNomOriginal;

    private Long etablissementId;

    public Devoir() {}

    /** Le type, ramene a une valeur connue. Une ligne sans type est un devoir. */
    public String typeNormalise() {
        if (type == null || type.isBlank()) return TYPE_DEVOIR;
        String t = type.trim().toUpperCase();
        return switch (t) {
            case TYPE_EXERCICE, TYPE_TD, TYPE_TP, TYPE_DEVOIR -> t;
            default -> TYPE_DEVOIR;
        };
    }

    /** Ce que lisent l'enseignant et le parent. */
    public String libelleType() {
        return switch (typeNormalise()) {
            case TYPE_EXERCICE -> "Exercices";
            case TYPE_TD -> "Travaux dirigés";
            case TYPE_TP -> "Travaux pratiques";
            default -> "Devoir à la maison";
        };
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTitre() { return titre; }
    public void setTitre(String titre) { this.titre = titre; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Matiere getMatiere() { return matiere; }
    public void setMatiere(Matiere matiere) { this.matiere = matiere; }
    public Classe getClasse() { return classe; }
    public void setClasse(Classe classe) { this.classe = classe; }
    public Long getEnseignantId() { return enseignantId; }
    public void setEnseignantId(Long enseignantId) { this.enseignantId = enseignantId; }
    public LocalDate getDatePublication() { return datePublication; }
    public void setDatePublication(LocalDate datePublication) { this.datePublication = datePublication; }
    public LocalDate getDateEcheance() { return dateEcheance; }
    public void setDateEcheance(LocalDate dateEcheance) { this.dateEcheance = dateEcheance; }
    public String getPriorite() { return priorite; }
    public void setPriorite(String priorite) { this.priorite = priorite; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public String getPieceJointePath() { return pieceJointePath; }
    public void setPieceJointePath(String pieceJointePath) { this.pieceJointePath = pieceJointePath; }
    public String getPieceJointeNomOriginal() { return pieceJointeNomOriginal; }
    public void setPieceJointeNomOriginal(String pieceJointeNomOriginal) { this.pieceJointeNomOriginal = pieceJointeNomOriginal; }
    public Long getEtablissementId() { return etablissementId; }
    public void setEtablissementId(Long etablissementId) { this.etablissementId = etablissementId; }
}
