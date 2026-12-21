package holyflame.administration.service;

import holyflame.administration.model.Note;
import holyflame.administration.model.PublicationNotes;
import holyflame.administration.repository.PublicationNotesRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quelles notes l'administration a decide de montrer aux parents.
 *
 * {@code Note.statut} vaut « PUBLIE » des la construction de l'objet : toute note saisie
 * etait visible des parents sur-le-champ. Les etablissements voulaient l'inverse — decider
 * eux-memes, evaluation par evaluation, quand une note sort.
 *
 * La regle : un parent voit une note si l'enseignant l'a saisie (statut PUBLIE, son etat de
 * travail) ET si l'administration a publie ce type d'evaluation pour cette classe et ce
 * trimestre. Les deux conditions, jamais une seule.
 */
@Service
public class PublicationNotesService {

    /**
     * Les types d'evaluation, dans l'ordre ou une ecole les publie au fil du trimestre,
     * avec le libelle que lit le personnel.
     *
     * Ce sont les memes valeurs que {@code Note.TYPE_*} et les memes libelles que l'ecran de
     * saisie : une ecole qui publie « Devoir 2 » doit retrouver exactement le mot qu'elle a
     * choisi en saisissant la note.
     */
    public static final Map<String, String> TYPES = new LinkedHashMap<>();
    static {
        TYPES.put(Note.TYPE_DEVOIR, "Devoir 1");
        TYPES.put(Note.TYPE_DEVOIR2, "Devoir 2");
        TYPES.put(Note.TYPE_DEVOIR3, "Devoir 3");
        TYPES.put(Note.TYPE_EXAMEN, "Examen");
        TYPES.put(Note.TYPE_PARTICIPATION, "Participation");
        TYPES.put(Note.TYPE_TP, "Travaux pratiques");
    }

    @Autowired private PublicationNotesRepository publicationRepository;

    /**
     * Les parents de cette classe voient-ils les notes de cette evaluation ?
     *
     * Faux sans ligne en base : l'ecole qui n'a rien decide ne montre rien.
     */
    public boolean estPublie(Long etablissementId, Long classeId, Integer trimestre,
                             String typeEvaluation, String anneeScolaire) {
        if (etablissementId == null || classeId == null || trimestre == null
                || typeEvaluation == null || anneeScolaire == null) {
            return false;
        }
        return publicationRepository
            .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                etablissementId, classeId, trimestre, Note.normalizeType(typeEvaluation), anneeScolaire)
            .map(PublicationNotes::isPublie)
            .orElse(false);
    }

    /**
     * Les types publies pour une classe et un trimestre, en une seule requete.
     *
     * A utiliser pour filtrer une liste de notes. Interroger {@link #estPublie} note par note
     * lancerait une requete par ligne, et la page d'accueil d'un parent en affiche des dizaines.
     */
    public Set<String> typesPublies(Long etablissementId, Long classeId, Integer trimestre,
                                    String anneeScolaire) {
        Set<String> publies = new HashSet<>();
        if (etablissementId == null || classeId == null || trimestre == null || anneeScolaire == null) {
            return publies;
        }
        for (PublicationNotes p : publicationRepository
                .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                    etablissementId, classeId, trimestre, anneeScolaire)) {
            if (p.isPublie()) publies.add(p.getTypeEvaluation());
        }
        return publies;
    }

    /**
     * Les notes qu'un parent a le droit de voir, parmi celles d'un enfant.
     *
     * Rassemble les deux conditions en un seul endroit pour qu'elles ne puissent pas diverger :
     * l'enseignant a saisi la note, et l'administration a publie son type. Le regroupement par
     * trimestre evite une requete par note.
     */
    public List<Note> notesVisiblesParLeParent(List<Note> notes, Long etablissementId,
                                               Long classeId, String anneeScolaire) {
        if (notes == null || notes.isEmpty()) return List.of();

        Map<Integer, Set<String>> publiesParTrimestre = new LinkedHashMap<>();
        return notes.stream()
            .filter(n -> "PUBLIE".equals(n.getStatut()))
            .filter(n -> {
                if (n.getTrimestre() == null) return false;
                Set<String> publies = publiesParTrimestre.computeIfAbsent(
                    n.getTrimestre(),
                    t -> typesPublies(etablissementId, classeId, t, anneeScolaire));
                return publies.contains(Note.normalizeType(n.getType()));
            })
            .toList();
    }

    /**
     * Bascule une evaluation et renvoie le nouvel etat.
     *
     * La ligne est creee au premier basculement : une ecole de vingt classes n'a pas besoin
     * de trois cent soixante lignes decrivant l'etat par defaut.
     */
    @Transactional
    public boolean basculer(Long etablissementId, Long classeId, Integer trimestre,
                            String typeEvaluation, String anneeScolaire, Long utilisateurId) {
        String type = Note.normalizeType(typeEvaluation);
        PublicationNotes publication = publicationRepository
            .findByEtablissementIdAndClasseIdAndTrimestreAndTypeEvaluationAndAnneeScolaire(
                etablissementId, classeId, trimestre, type, anneeScolaire)
            .orElseGet(() -> new PublicationNotes(etablissementId, classeId, trimestre, type, anneeScolaire));

        publication.setPublie(!publication.isPublie());
        publication.setChangeAt(LocalDateTime.now());
        publication.setChangeParId(utilisateurId);
        publicationRepository.save(publication);
        return publication.isPublie();
    }

    /**
     * L'etat des six types pour une classe et un trimestre.
     *
     * Toujours les six clefs, meme sans ligne en base : l'ecran affiche six boutons et n'a
     * pas a savoir lesquels ont deja ete touches.
     */
    public Map<String, Boolean> etatParType(Long etablissementId, Long classeId,
                                            Integer trimestre, String anneeScolaire) {
        Map<String, Boolean> etats = new LinkedHashMap<>();
        for (String type : TYPES.keySet()) {
            etats.put(type, false);
        }
        if (etablissementId == null || classeId == null || trimestre == null || anneeScolaire == null) {
            return etats;
        }
        for (String publie : typesPublies(etablissementId, classeId, trimestre, anneeScolaire)) {
            if (etats.containsKey(publie)) etats.put(publie, true);
        }
        return etats;
    }

    /** Le libelle lisible d'un type, ou le code lui-meme s'il est inconnu. */
    public String libelle(String typeEvaluation) {
        return TYPES.getOrDefault(Note.normalizeType(typeEvaluation), typeEvaluation);
    }
}
