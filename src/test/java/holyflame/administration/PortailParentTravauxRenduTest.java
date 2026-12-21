package holyflame.administration;

import holyflame.administration.model.Classe;
import holyflame.administration.model.Devoir;
import holyflame.administration.model.Eleve;
import holyflame.administration.model.Matiere;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.FileTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le rendu reel de la page « Travaux et devoirs » du portail parent.
 *
 * Les exercices, TD et TP publies par les enseignants n'atteignaient pas les parents : le
 * compteur du tableau de bord se calculait a partir des NOTES de type devoir, donc du
 * travail deja corrige. Cette page montre ce que l'enfant doit encore rendre.
 *
 * Comme pour le bulletin indisponible, on rend le gabarit pour de vrai : une expression
 * Thymeleaf fausse ne se voit qu'a l'execution, c'est-a-dire sur une page blanche chez le
 * parent. Ni Spring ni base de donnees ici — Thymeleaf seul.
 */
@DisplayName("La page « Travaux et devoirs » du portail parent")
class PortailParentTravauxRenduTest {

    private static final LocalDate AUJOURD_HUI = LocalDate.of(2026, 1, 15);

    private WebContext contexteWeb() {
        JakartaServletWebApplication application =
            JakartaServletWebApplication.buildApplication(new MockServletContext());
        WebContext contexte = new WebContext(
            application.buildExchange(new MockHttpServletRequest(), new MockHttpServletResponse()),
            Locale.FRENCH);
        contexte.setVariable("aujourdHui", AUJOURD_HUI);
        contexte.setVariable("nomParent", "Madame KONAN");
        return contexte;
    }

    private String rendre(WebContext contexte) {
        FileTemplateResolver resolveur = new FileTemplateResolver();
        resolveur.setPrefix("src/main/resources/templates/");
        resolveur.setSuffix(".html");
        resolveur.setTemplateMode(TemplateMode.HTML);
        resolveur.setCharacterEncoding("UTF-8");
        resolveur.setCacheable(false);

        SpringTemplateEngine moteur = new SpringTemplateEngine();
        moteur.setTemplateResolver(resolveur);
        return moteur.process("portail-parent-travaux", contexte);
    }

    private Devoir travail(String titre, String type, LocalDate echeance, String matiere) {
        Devoir devoir = new Devoir();
        devoir.setTitre(titre);
        devoir.setType(type);
        devoir.setDateEcheance(echeance);
        if (matiere != null) {
            Matiere m = new Matiere();
            m.setNom(matiere);
            devoir.setMatiere(m);
        }
        return devoir;
    }

    private Map<String, Object> bloc(String prenom, String nom, String nomClasse,
                                     List<Devoir> aVenir, List<Devoir> passes) {
        Eleve eleve = new Eleve();
        eleve.setPrenom(prenom);
        eleve.setNom(nom);

        Classe classe = null;
        if (nomClasse != null) {
            classe = new Classe();
            classe.setNom(nomClasse);
            eleve.setClasse(classe);
        }

        Map<String, Object> bloc = new LinkedHashMap<>();
        bloc.put("eleve", eleve);
        bloc.put("classe", classe);
        bloc.put("aVenir", aVenir);
        bloc.put("passes", passes);
        return bloc;
    }

    private WebContext contexteAvecTravaux() {
        List<Devoir> aVenir = List.of(
            travail("Exercices sur les fractions", Devoir.TYPE_EXERCICE, LocalDate.of(2026, 1, 20), "Mathématiques"),
            travail("TP de dissection", Devoir.TYPE_TP, AUJOURD_HUI, "SVT"));
        List<Devoir> passes = List.of(
            travail("Rédaction sur le voyage", Devoir.TYPE_DEVOIR, LocalDate.of(2026, 1, 8), "Français"));

        List<Map<String, Object>> parEnfant = new ArrayList<>();
        parEnfant.add(bloc("Amara", "KONAN", "6ème A", aVenir, passes));

        WebContext contexte = contexteWeb();
        contexte.setVariable("travauxParEnfant", parEnfant);
        contexte.setVariable("totalAVenir", 2);
        return contexte;
    }

    @Test
    @DisplayName("se rend sans erreur et nomme chaque travail")
    void seRendSansErreurEtNommeChaqueTravail() {
        String html = rendre(contexteAvecTravaux());

        assertTrue(html.contains("Travaux et devoirs"), "le titre de la page");
        assertTrue(html.contains("Exercices sur les fractions"), "le titre du travail a rendre");
        assertTrue(html.contains("Amara KONAN"), "l'enfant concerne doit etre nomme");
        assertTrue(html.contains("6ème A"), "la classe doit etre nommee");
    }

    /**
     * La demande est explicite : exercices, travaux diriges et TP, pas seulement « devoir ».
     * Un parent doit voir de quelle nature est le travail sans ouvrir la piece jointe.
     */
    @Test
    @DisplayName("distingue les exercices des TP")
    void distingueLesExercicesDesTp() {
        String html = rendre(contexteAvecTravaux());

        assertTrue(html.contains("Exercices"), "la nature « exercices » doit apparaitre");
        assertTrue(html.contains("Travaux pratiques"), "la nature « TP » doit apparaitre en toutes lettres");
    }

    /**
     * Une echeance du jour est la seule information vraiment urgente de la page.
     */
    @Test
    @DisplayName("signale ce qui est a rendre aujourd'hui")
    void signaleCeQuiEstARendreAujourdhui() {
        String html = rendre(contexteAvecTravaux());

        assertTrue(html.contains("20/01/2026"), "l'echeance doit etre mise en forme en jour/mois/annee");
        assertTrue(html.contains("Aujourd'hui"), "une echeance du jour doit etre signalee");
        assertTrue(html.contains("2 travaux sont à rendre."),
            "le compte en tete de page doit etre juste");
    }

    /**
     * Les echeances passees restent consultables, mais repliees : ce qui compte pour un
     * parent, c'est ce que l'enfant doit encore rendre.
     */
    @Test
    @DisplayName("garde les travaux passes dans une section repliee")
    void gardeLesTravauxPassesDansUneSectionRepliee() {
        String html = rendre(contexteAvecTravaux());

        assertTrue(html.contains("Travaux dont l'échéance est passée"));
        assertTrue(html.contains("Rédaction sur le voyage"));
        assertTrue(html.contains("<details"), "les travaux passes ne doivent pas occuper l'ecran");
    }

    @Test
    @DisplayName("ne laisse aucun reste de gabarit dans la page")
    void neLaisseAucunResteDeGabarit() {
        String html = rendre(contexteAvecTravaux());

        assertFalse(html.contains("th:text"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("th:each"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("${"), "aucune expression ne doit rester telle quelle");
        assertTrue(html.contains("href=\"/portail-parent\""),
            "le lien de retour doit etre resolu en une vraie adresse");
    }

    /**
     * Le cas ordinaire en debut d'annee, ou pendant les vacances : rien n'a ete donne.
     * La page doit le dire, pas afficher un cadre vide.
     */
    @Test
    @DisplayName("dit clairement quand il n'y a rien a rendre")
    void ditClairementQuandIlNyARienARendre() {
        List<Map<String, Object>> parEnfant = new ArrayList<>();
        parEnfant.add(bloc("Amara", "KONAN", "6ème A", List.of(), List.of()));

        WebContext contexte = contexteWeb();
        contexte.setVariable("travauxParEnfant", parEnfant);
        contexte.setVariable("totalAVenir", 0);

        String html = rendre(contexte);

        assertTrue(html.contains("Aucun travail à rendre pour le moment."));
        assertTrue(html.contains("Rien à rendre pour l'instant."));
        assertFalse(html.contains("Travaux dont l'échéance est passée"),
            "pas de section « passes » quand il n'y en a aucun");
    }

    /**
     * Un enfant sans classe — inscrit mais pas encore affecte — ne doit pas casser la page
     * du parent, ni celle de ses freres et soeurs affiches a cote.
     */
    @Test
    @DisplayName("tient debout pour un enfant sans classe")
    void tientDeboutPourUnEnfantSansClasse() {
        List<Map<String, Object>> parEnfant = new ArrayList<>();
        parEnfant.add(bloc("Issa", "KONAN", null, List.of(), List.of()));

        WebContext contexte = contexteWeb();
        contexte.setVariable("travauxParEnfant", parEnfant);
        contexte.setVariable("totalAVenir", 0);

        String html = rendre(contexte);

        assertTrue(html.contains("Issa KONAN"));
        assertTrue(html.contains("Sans classe"));
        assertFalse(html.contains(">null<"), "aucun « null » ne doit s'afficher au parent");
    }

    /**
     * Un parent dont le rattachement n'a pas encore ete valide par le secretariat.
     */
    @Test
    @DisplayName("explique l'absence d'enfant rattache")
    void expliqueLAbsenceDEnfantRattache() {
        WebContext contexte = contexteWeb();
        contexte.setVariable("travauxParEnfant", List.of());
        contexte.setVariable("totalAVenir", 0);

        String html = rendre(contexte);

        assertTrue(html.contains("Aucun enfant n'est rattaché à votre compte."));
    }
}
