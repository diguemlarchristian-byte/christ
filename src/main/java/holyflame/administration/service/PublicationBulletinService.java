package holyflame.administration.service;

import holyflame.administration.model.PublicationBulletin;
import holyflame.administration.repository.PublicationBulletinRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Qui decide qu'un bulletin devient visible aux parents, et quand.
 *
 * L'ecole saisit les notes sur plusieurs semaines. Tant que le conseil de classe n'a pas eu
 * lieu, un bulletin est un brouillon : des matieres manquent, une moyenne peut encore bouger,
 * un rang n'a pas de sens. Le parent voyait pourtant tout cela en direct, et telephonait a
 * l'ecole pour une moyenne qui n'etait pas encore la bonne.
 *
 * La regle tient en une phrase : un bulletin n'est visible au parent que si l'ecole l'a
 * publie pour cette classe et ce trimestre. Le personnel, lui, le voit toujours — c'est son
 * outil de travail.
 */
@Service
public class PublicationBulletinService {

    /** Les trimestres d'une annee scolaire, dans l'ordre ou l'ecole les publiera. */
    public static final List<Integer> TRIMESTRES = List.of(1, 2, 3);

    @Autowired private PublicationBulletinRepository publicationRepository;

    /**
     * Les parents de cette classe peuvent-ils consulter ce bulletin ?
     *
     * Faux en l'absence de ligne : une ecole qui n'a jamais ouvert ce reglage garde ses
     * bulletins fermes. Le defaut prudent est celui qui ne montre rien, pas celui qui montre
     * tout, parce qu'un bulletin montre trop tot ne se reprend pas.
     */
    public boolean estPublie(Long etablissementId, Long classeId, Integer trimestre, String anneeScolaire) {
        if (etablissementId == null || classeId == null || trimestre == null || anneeScolaire == null) {
            return false;
        }
        return publicationRepository
            .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                etablissementId, classeId, trimestre, anneeScolaire)
            .map(PublicationBulletin::isPublie)
            .orElse(false);
    }

    /**
     * Bascule l'etat d'une classe pour un trimestre et renvoie le nouvel etat.
     *
     * La ligne est creee au premier basculement plutot qu'a la creation de la classe : une
     * ecole de vingt classes n'a pas besoin de soixante lignes decrivant un etat qui est
     * deja le defaut.
     */
    @Transactional
    public boolean basculer(Long etablissementId, Long classeId, Integer trimestre,
                            String anneeScolaire, Long utilisateurId) {
        PublicationBulletin publication = publicationRepository
            .findByEtablissementIdAndClasseIdAndTrimestreAndAnneeScolaire(
                etablissementId, classeId, trimestre, anneeScolaire)
            .orElseGet(() -> new PublicationBulletin(etablissementId, classeId, trimestre, anneeScolaire));

        publication.setPublie(!publication.isPublie());
        publication.setChangeAt(LocalDateTime.now());
        publication.setChangeParId(utilisateurId);
        publicationRepository.save(publication);
        return publication.isPublie();
    }

    /**
     * L'etat des trois trimestres d'une classe, trimestre par trimestre.
     *
     * Toujours les trois clefs, meme sans ligne en base : l'ecran affiche les trois boutons
     * et n'a pas a savoir lesquels ont deja une ligne.
     */
    public Map<Integer, Boolean> etatParTrimestre(Long etablissementId, Long classeId, String anneeScolaire) {
        Map<Integer, Boolean> etats = new LinkedHashMap<>();
        for (Integer trimestre : TRIMESTRES) {
            etats.put(trimestre, false);
        }
        if (etablissementId == null || classeId == null || anneeScolaire == null) {
            return etats;
        }
        for (PublicationBulletin p : publicationRepository
                .findByEtablissementIdAndClasseIdAndAnneeScolaire(etablissementId, classeId, anneeScolaire)) {
            if (etats.containsKey(p.getTrimestre())) {
                etats.put(p.getTrimestre(), p.isPublie());
            }
        }
        return etats;
    }

    /**
     * Les classes dont au moins un trimestre est publie, pour l'affichage d'ensemble.
     *
     * Rend une cle « classeId-trimestre » plutot qu'une structure imbriquee : Thymeleaf lit
     * une map plate sans detour, et l'ecran n'a besoin de rien de plus.
     */
    public Map<String, Boolean> etatsDeLEtablissement(Long etablissementId, String anneeScolaire) {
        Map<String, Boolean> etats = new LinkedHashMap<>();
        if (etablissementId == null || anneeScolaire == null) return etats;

        for (PublicationBulletin p : publicationRepository
                .findByEtablissementIdAndAnneeScolaire(etablissementId, anneeScolaire)) {
            etats.put(p.getClasseId() + "-" + p.getTrimestre(), p.isPublie());
        }
        return etats;
    }
}
