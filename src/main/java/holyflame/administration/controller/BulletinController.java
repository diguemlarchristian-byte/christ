package holyflame.administration.controller;

import holyflame.administration.model.Conduite;
import holyflame.administration.model.Eleve;
import holyflame.administration.model.Utilisateur;
import holyflame.administration.repository.ClasseRepository;
import holyflame.administration.repository.ConduiteRepository;
import holyflame.administration.repository.EleveRepository;
import holyflame.administration.repository.ParametreRepository;
import holyflame.administration.service.BulletinPdfService;
import holyflame.administration.service.BulletinService;
import holyflame.administration.service.EtablissementService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/bulletins")
public class BulletinController {

    @Autowired private EleveRepository eleveRepository;
    @Autowired private ClasseRepository classeRepository;
    @Autowired private ParametreRepository parametreRepository;
    @Autowired private ConduiteRepository conduiteRepository;
    @Autowired private EtablissementService etablissementService;
    @Autowired private holyflame.administration.service.AnneeScolaireService anneeScolaireService;
    @Autowired private BulletinService bulletinService;
    @Autowired private BulletinPdfService bulletinPdfService;
    @Autowired private holyflame.administration.service.HorlogeService horlogeService;
    @Autowired private holyflame.administration.service.PublicationBulletinService publicationBulletinService;

    /**
     * Ce parent a-t-il le droit de voir ce bulletin maintenant ?
     *
     * Deux conditions distinctes, qu'il ne faut pas confondre : c'est bien son enfant
     * (verifie par l'appelant), et l'ecole a publie le bulletin de cette classe pour ce
     * trimestre. La seconde manquait : un parent pouvait ouvrir le bulletin en pleine
     * saisie des notes, avec des matieres absentes et une moyenne qui bougeait encore.
     *
     * Un eleve sans classe n'a pas de bulletin publiable : la reponse est non, ce qui est
     * le sens prudent.
     */
    private boolean bulletinVisibleParLeParent(Eleve eleve, Integer trimestre, Long etabId) {
        Long classeId = eleve.getClasse() != null ? eleve.getClasse().getId() : null;
        return publicationBulletinService.estPublie(
            etabId, classeId, trimestre, etablissementService.getAnneeScolaireActive());
    }

    /** Le nom de l'ecole, ou le nom du logiciel tant qu'aucun n'a ete saisi. */
    private String nomEtablissement() {
        holyflame.administration.model.Etablissement etab = etablissementService.getCurrentEtablissement();
        return etab != null && etab.getNom() != null && !etab.getNom().isBlank() ? etab.getNom() : "HolyFlame";
    }

    /** En-tete etablissement (parametres reels) partage entre l'affichage HTML et le PDF. */
    private Map<String, Object> buildEnTeteEtablissement(Long etabId) {
        holyflame.administration.model.Etablissement etab = etablissementService.getCurrentEtablissement();
        Map<String, Object> enTete = new LinkedHashMap<>();
        enTete.put("nomEtab", etab != null && etab.getNom() != null && !etab.getNom().isBlank() ? etab.getNom() : "HolyFlame");
        enTete.put("adresseEtab", etab != null && etab.getAdresse() != null ? etab.getAdresse() : "");
        enTete.put("emailEtab", parametreRepository.findByCleAndEtablissementId("EMAIL_ECOLE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(""));
        enTete.put("logoPath", parametreRepository.findByCleAndEtablissementId("LOGO_ETAB", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null));
        enTete.put("devise", parametreRepository.findByCleAndEtablissementId("DEVISE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null));
        enTete.put("chefEtablissement", parametreRepository.findByCleAndEtablissementId("CONTACT_PRINCIPAL", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null));
        return enTete;
    }

    @GetMapping
    public String liste(@RequestParam(required = false) Long classeId,
                        @RequestParam(required = false) String q, Model model) {
        Long etabId = etablissementService.getCurrentEtablissementId();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean estParent = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_PARENT".equals(a.getAuthority()));

        List<Eleve> eleves;
        if (estParent) {
            // Un parent ne voit jamais que ses propres enfants, jamais une classe ou un etablissement entier.
            eleves = eleveRepository.findAllByParentEmailAnyOrderByNomAsc(auth.getName());
            classeId = null;
        } else if (classeId != null) {
            boolean classeAutorisee = classeRepository.findById(classeId)
                .filter(c -> etabId != null && etabId.equals(c.getEtablissementId()))
                .isPresent();
            eleves = classeAutorisee ? eleveRepository.findByClasseIdOrderByNomAsc(classeId) : List.of();
        } else {
            eleves = eleveRepository.findByEtablissementIdOrderByNomAscPrenomAsc(etabId);
        }

        if (q != null && !q.isBlank()) {
            String terme = q.trim().toLowerCase();
            eleves = eleves.stream()
                .filter(e -> (e.getNom() != null && e.getNom().toLowerCase().contains(terme))
                    || (e.getPrenom() != null && e.getPrenom().toLowerCase().contains(terme))
                    || (e.getMatricule() != null && e.getMatricule().toLowerCase().contains(terme)))
                .toList();
        }

        model.addAttribute("eleves",  eleves);
        model.addAttribute("classes", classeRepository.findByEtablissementId(etabId));
        model.addAttribute("classeId", classeId);
        model.addAttribute("q", q);
        model.addAttribute("utilisateurConnecte", etablissementService.getCurrentUtilisateur());

        // Les boutons de publication ne concernent que le personnel, et n'ont de sens que
        // pour une classe precise : publier « tout l'etablissement » d'un clic serait une
        // decision trop lourde pour un bouton qu'on presse par erreur.
        if (!estParent && classeId != null) {
            model.addAttribute("publicationParTrimestre",
                publicationBulletinService.etatParTrimestre(
                    etabId, classeId, etablissementService.getAnneeScolaireActive()));
            model.addAttribute("classeChoisie",
                classeRepository.findById(classeId).orElse(null));
        }
        model.addAttribute("anneeScolaireActive", etablissementService.getAnneeScolaireActive());
        return "bulletins";
    }

    /**
     * L'ecole ouvre ou ferme les bulletins d'une classe pour un trimestre.
     *
     * Un seul bouton qui bascule, plutot que « publier » et « depublier » separes : l'ecran
     * montre l'etat actuel, et l'action disponible est toujours l'inverse. Deux boutons dont
     * un seul agit invitent a cliquer sur le mauvais.
     */
    @PostMapping("/publication")
    public String basculerPublication(@RequestParam Long classeId,
                                      @RequestParam Integer trimestre,
                                      RedirectAttributes ra) {
        Long etabId = etablissementService.getCurrentEtablissementId();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean estParent = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_PARENT".equals(a.getAuthority()));
        if (estParent) {
            // Un parent a la fonctionnalite BULLETINS par defaut : sans ce controle, il
            // pourrait publier le bulletin de son propre enfant.
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Action reservee au personnel de l'etablissement.");
        }

        // La classe doit appartenir a cette ecole : l'identifiant vient du formulaire, donc
        // du navigateur, donc de quelqu'un qui peut le remplacer par celui d'une autre ecole.
        holyflame.administration.model.Classe classe = classeRepository.findById(classeId)
            .filter(c -> etabId != null && etabId.equals(c.getEtablissementId()))
            .orElse(null);
        if (classe == null) {
            ra.addFlashAttribute("erreur", "Classe introuvable.");
            return "redirect:/bulletins";
        }
        if (trimestre == null || !holyflame.administration.service.PublicationBulletinService.TRIMESTRES.contains(trimestre)) {
            ra.addFlashAttribute("erreur", "Trimestre invalide.");
            return "redirect:/bulletins?classeId=" + classeId;
        }

        holyflame.administration.model.Utilisateur utilisateur = etablissementService.getCurrentUtilisateur();
        boolean publieMaintenant = publicationBulletinService.basculer(
            etabId, classeId, trimestre, etablissementService.getAnneeScolaireActive(),
            utilisateur != null ? utilisateur.getId() : null);

        ra.addFlashAttribute("succes", publieMaintenant
            ? "Les bulletins du trimestre " + trimestre + " de la classe " + classe.getNom()
              + " sont maintenant visibles par les parents."
            : "Les bulletins du trimestre " + trimestre + " de la classe " + classe.getNom()
              + " ne sont plus visibles par les parents.");
        return "redirect:/bulletins?classeId=" + classeId;
    }

    // ── Hub des options d'impression (individuelle / par classe / etablissement) ──
    @GetMapping("/options")
    public String options(Model model) {
        Long etabId = etablissementService.getCurrentEtablissementId();
        model.addAttribute("classes", classeRepository.findByEtablissementId(etabId));
        model.addAttribute("utilisateurConnecte", etablissementService.getCurrentUtilisateur());
        return "bulletins-options";
    }

    // ── Impression en lot : tous les bulletins d'une classe pour un trimestre ──
    @GetMapping("/impression")
    public String impressionClasse(@RequestParam(required = false) Long classeId,
                                   @RequestParam(defaultValue = "1") Integer trimestre,
                                   Model model) {
        Long etabId = etablissementService.getCurrentEtablissementId();
        Authentication authImpression = SecurityContextHolder.getContext().getAuthentication();
        boolean estParentImpression = authImpression != null && authImpression.getAuthorities().stream()
            .anyMatch(a -> "ROLE_PARENT".equals(a.getAuthority()));
        if (estParentImpression) {
            // L'impression en lot est une action de gestion (classe/etablissement entier) : jamais pour un parent.
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Action reservee au personnel de l'etablissement.");
        }

        boolean classeAutoriseeImpression = classeId == null || classeRepository.findById(classeId)
            .filter(c -> etabId != null && etabId.equals(c.getEtablissementId()))
            .isPresent();
        List<Eleve> eleves = !classeAutoriseeImpression ? List.of()
            : classeId != null
            ? eleveRepository.findByClasseIdOrderByNomAsc(classeId)
            : eleveRepository.findByEtablissementIdOrderByNomAscPrenomAsc(etabId);

        List<Map<String, Object>> bulletins = new ArrayList<>();
        for (Eleve eleve : eleves) {
            bulletins.add(bulletinService.calculerBulletin(eleve, trimestre, etabId));
        }

        // ── En-tete etablissement (parametres reels), identique au bulletin individuel ──
        holyflame.administration.model.Etablissement etabListe = etablissementService.getCurrentEtablissement();
        String nomEtab = etabListe != null && etabListe.getNom() != null && !etabListe.getNom().isBlank()
            ? etabListe.getNom() : "HolyFlame";
        String adresseEtab = etabListe != null && etabListe.getAdresse() != null ? etabListe.getAdresse() : "";
        String emailEtab = parametreRepository.findByCleAndEtablissementId("EMAIL_ECOLE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse("");
        String logoPath = parametreRepository.findByCleAndEtablissementId("LOGO_ETAB", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);
        String devise = parametreRepository.findByCleAndEtablissementId("DEVISE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);
        String chefEtablissement = parametreRepository.findByCleAndEtablissementId("CONTACT_PRINCIPAL", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);
        String classeNom = classeId != null
            ? classeRepository.findById(classeId).map(c -> c.getNom()).orElse("Toutes les classes")
            : "Toutes les classes";

        model.addAttribute("bulletins",  bulletins);
        model.addAttribute("trimestre",  trimestre);
        model.addAttribute("classeNom",  classeNom);
        model.addAttribute("nomEtab",    nomEtab);
        model.addAttribute("adresseEtab", adresseEtab);
        model.addAttribute("emailEtab",  emailEtab);
        model.addAttribute("logoPath",   logoPath);
        model.addAttribute("devise",     devise);
        model.addAttribute("chefEtablissement", chefEtablissement);
        model.addAttribute("classeId",   classeId);
        model.addAttribute("classes",    classeRepository.findByEtablissementId(etabId));
        model.addAttribute("trimestres", List.of(1, 2, 3));
        return "bulletins-impression";
    }

    @GetMapping("/{eleveId}")
    public String bulletin(@PathVariable Long eleveId,
                           @RequestParam(defaultValue = "1") Integer trimestre,
                           Model model,
                           RedirectAttributes ra) {
        Long etabId = etablissementService.getCurrentEtablissementId();
        Eleve eleve = eleveRepository.findById(eleveId).orElse(null);
        if (eleve == null || etabId == null || !etabId.equals(eleve.getEtablissementId())) {
            ra.addFlashAttribute("erreur", "Élève introuvable.");
            return "redirect:/bulletins";
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean estParent = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_PARENT".equals(a.getAuthority()));
        if (estParent) {
            String email = auth.getName();
            boolean estMonEnfant = email.equalsIgnoreCase(eleve.getEmailParent())
                || email.equalsIgnoreCase(eleve.getPereEmail())
                || email.equalsIgnoreCase(eleve.getMereEmail());
            if (!estMonEnfant) {
                ra.addFlashAttribute("erreurMsg", "Vous n'avez pas accès au bulletin de cet élève.");
                return "redirect:/portail-parent";
            }
            // L'ecole n'a pas encore publie ce bulletin. Ce n'est pas un refus d'acces mais
            // une attente : on l'explique au lieu de renvoyer une erreur que le parent
            // prendrait pour une panne, et qui le ferait telephoner au secretariat.
            if (!bulletinVisibleParLeParent(eleve, trimestre, etabId)) {
                model.addAttribute("eleve", eleve);
                model.addAttribute("trimestre", trimestre);
                model.addAttribute("nomEtab", nomEtablissement());
                model.addAttribute("utilisateurConnecte", etablissementService.getCurrentUtilisateur());
                return "bulletin-indisponible";
            }
        }

        Map<String, Object> donnees = bulletinService.calculerBulletin(eleve, trimestre, etabId);

        // ── Chef d'etablissement et en-tete (parametres reels) ──
        String chefEtablissement = parametreRepository.findByCleAndEtablissementId("CONTACT_PRINCIPAL", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);
        holyflame.administration.model.Etablissement etab = etablissementService.getCurrentEtablissement();
        String nomEtab = etab != null && etab.getNom() != null && !etab.getNom().isBlank() ? etab.getNom() : "HolyFlame";
        String adresseEtab = etab != null && etab.getAdresse() != null ? etab.getAdresse() : "";
        String emailEtab = parametreRepository.findByCleAndEtablissementId("EMAIL_ECOLE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse("");
        String logoPath = parametreRepository.findByCleAndEtablissementId("LOGO_ETAB", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);
        String devise = parametreRepository.findByCleAndEtablissementId("DEVISE", etabId)
            .map(p -> p.getValeur()).filter(v -> v != null && !v.isBlank()).orElse(null);

        model.addAllAttributes(donnees);
        model.addAttribute("trimestre", trimestre);
        model.addAttribute("chefEtablissement", chefEtablissement);
        model.addAttribute("nomEtab", nomEtab);
        model.addAttribute("adresseEtab", adresseEtab);
        model.addAttribute("emailEtab", emailEtab);
        model.addAttribute("logoPath", logoPath);
        model.addAttribute("devise", devise);
        boolean estAdminOuEnseignant = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_ENSEIGNANT".equals(a.getAuthority()));
        model.addAttribute("estAdminOuEnseignant", estAdminOuEnseignant);
        model.addAttribute("baseUrl", "/bulletins/" + eleve.getId());
        model.addAttribute("retourUrl", estAdminOuEnseignant ? "/bulletins" : (estParent ? "/portail-parent" : "/portail"));
        return "bulletin";
    }

    /** Telechargement du bulletin en PDF genere cote serveur (memes controles d'acces que la vue HTML). */
    @GetMapping("/{eleveId}/pdf")
    public void bulletinPdf(@PathVariable Long eleveId,
                            @RequestParam(defaultValue = "1") Integer trimestre,
                            HttpServletResponse response,
                            RedirectAttributes ra) throws IOException {
        Long etabId = etablissementService.getCurrentEtablissementId();
        Eleve eleve = eleveRepository.findById(eleveId).orElse(null);
        if (eleve == null || etabId == null || !etabId.equals(eleve.getEtablissementId())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean estParent = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_PARENT".equals(a.getAuthority()));
        if (estParent) {
            String email = auth.getName();
            boolean estMonEnfant = email.equalsIgnoreCase(eleve.getEmailParent())
                || email.equalsIgnoreCase(eleve.getPereEmail())
                || email.equalsIgnoreCase(eleve.getMereEmail());
            if (!estMonEnfant) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            // Le PDF contourne la vue HTML : sans ce controle, il suffisait d'ajouter
            // « /pdf » a l'adresse pour recuperer un bulletin non publie.
            if (!bulletinVisibleParLeParent(eleve, trimestre, etabId)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "Ce bulletin n'a pas encore ete publie par l'etablissement.");
                return;
            }
        }

        byte[] pdf = bulletinPdfService.genererPdf(eleve, trimestre, etabId, buildEnTeteEtablissement(etabId));
        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition",
            "attachment; filename=\"bulletin-" + eleve.getNom() + "-" + eleve.getPrenom() + "-T" + trimestre + ".pdf\"");
        response.getOutputStream().write(pdf);
        response.getOutputStream().flush();
    }

    @PostMapping("/{eleveId}/conduite")
    public String enregistrerConduite(@PathVariable Long eleveId,
                                      @RequestParam Integer trimestre,
                                      @RequestParam String evaluation,
                                      @RequestParam(required = false) String commentaire,
                                      RedirectAttributes ra) {
        Authentication authConduite = SecurityContextHolder.getContext().getAuthentication();
        boolean autorise = authConduite != null && authConduite.getAuthorities().stream()
            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_ENSEIGNANT".equals(a.getAuthority()));
        if (!autorise) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Action reservee a l'administration et aux enseignants.");
        }
        Long etabIdConduite = etablissementService.getCurrentEtablissementId();
        Eleve eleve = eleveRepository.findById(eleveId).orElseThrow();
        if (etabIdConduite == null || !etabIdConduite.equals(eleve.getEtablissementId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN, "Élève introuvable dans cet établissement.");
        }
        String anneeScolaire = eleve.getClasse() != null ? eleve.getClasse().getAnneeScolaire() : null;
        if (anneeScolaire == null) {
            ra.addFlashAttribute("erreur", "Impossible d'enregistrer la conduite : aucune classe/annee scolaire associee.");
            return "redirect:/bulletins/" + eleveId + "?trimestre=" + trimestre;
        }
        anneeScolaireService.verifierModifiable(anneeScolaire, eleve.getEtablissementId());
        Conduite conduite = conduiteRepository.findByEleveAndTrimestreAndAnneeScolaire(eleve, trimestre, anneeScolaire)
            .orElseGet(Conduite::new);
        conduite.setEleve(eleve);
        conduite.setTrimestre(trimestre);
        conduite.setAnneeScolaire(anneeScolaire);
        conduite.setEvaluation(evaluation);
        conduite.setCommentaire(commentaire);
        conduite.setSaisieAt(horlogeService.maintenant());
        Utilisateur saisiPar = etablissementService.getCurrentUtilisateur();
        if (saisiPar != null) conduite.setSaisieParId(saisiPar.getId());
        conduiteRepository.save(conduite);
        return "redirect:/bulletins/" + eleveId + "?trimestre=" + trimestre;
    }
}
