package holyflame.administration;

import holyflame.administration.model.Eleve;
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

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le rendu reel de la page que voit le parent quand le bulletin n'est pas encore publie.
 *
 * Les autres tests de gabarits du projet lisent les fichiers comme du texte : ils attrapent
 * une apostrophe mal placee, pas une expression Thymeleaf fausse. Or une expression fausse ne
 * se voit qu'a l'execution — c'est-a-dire chez le parent, sur une page blanche.
 *
 * Ce test rend donc le gabarit pour de vrai. Il n'utilise ni Spring ni base de donnees :
 * Thymeleaf seul, en quelques millisecondes.
 */
@DisplayName("La page « bulletin pas encore disponible »")
class BulletinIndisponibleRenduTest {

    /**
     * Un contexte web minimal.
     *
     * Les adresses ecrites « @{/portail-parent} » sont relatives au contexte de deploiement :
     * Thymeleaf refuse de les resoudre sans requete. Les objets factices de spring-test
     * suffisent, et evitent de demarrer un serveur pour rendre une page de cinquante lignes.
     */
    private WebContext contexteWeb() {
        JakartaServletWebApplication application =
            JakartaServletWebApplication.buildApplication(new MockServletContext());
        return new WebContext(
            application.buildExchange(new MockHttpServletRequest(), new MockHttpServletResponse()),
            Locale.FRENCH);
    }

    private String rendre(String gabarit, WebContext contexte) {
        FileTemplateResolver resolveur = new FileTemplateResolver();
        resolveur.setPrefix("src/main/resources/templates/");
        resolveur.setSuffix(".html");
        resolveur.setTemplateMode(TemplateMode.HTML);
        resolveur.setCharacterEncoding("UTF-8");
        resolveur.setCacheable(false);

        // SpringTemplateEngine et non TemplateEngine : le moteur nu evalue ses expressions
        // avec OGNL, absent du projet, tandis que l'application utilise SpEL. Un test qui
        // rendrait avec un autre langage d'expression ne prouverait pas grand-chose.
        SpringTemplateEngine moteur = new SpringTemplateEngine();
        moteur.setTemplateResolver(resolveur);
        return moteur.process(gabarit, contexte);
    }

    private WebContext contexteParent() {
        Eleve eleve = new Eleve();
        eleve.setNom("KONAN");
        eleve.setPrenom("Amara");

        WebContext c = contexteWeb();
        c.setVariable("eleve", eleve);
        c.setVariable("trimestre", 2);
        c.setVariable("nomEtab", "École Sainte-Famille");
        return c;
    }

    @Test
    @DisplayName("se rend sans erreur et explique la situation")
    void seRendSansErreurEtExpliqueLaSituation() {
        String html = rendre("bulletin-indisponible", contexteParent());

        assertTrue(html.contains("Bulletin pas encore disponible"),
            "le titre doit dire ce qui se passe");
        assertTrue(html.contains("conseil de classe"),
            "le parent doit comprendre QUAND le bulletin arrivera, pas seulement qu'il manque");
    }

    /**
     * Un parent de trois enfants doit savoir lequel est concerne, et pour quel trimestre.
     * « Bulletin indisponible » tout court l'obligerait a telephoner au secretariat — ce que
     * cette page existe precisement pour eviter.
     */
    @Test
    @DisplayName("nomme l'enfant, le trimestre et l'ecole")
    void nommeLEnfantLeTrimestreEtLEcole() {
        String html = rendre("bulletin-indisponible", contexteParent());

        assertTrue(html.contains("Amara KONAN"), "l'enfant doit etre nomme");
        assertTrue(html.contains("trimestre 2"), "le trimestre doit etre precise");
        assertTrue(html.contains("École Sainte-Famille"), "l'ecole a contacter doit etre nommee");
    }

    /**
     * Aucune expression non resolue ne doit atteindre la page. Thymeleaf laisse passer
     * silencieusement une variable absente en affichant du vide : ce test verifie plutot
     * qu'aucun marqueur de gabarit ne subsiste dans le HTML rendu.
     */
    @Test
    @DisplayName("ne laisse aucun reste de gabarit dans la page")
    void neLaisseAucunResteDeGabarit() {
        String html = rendre("bulletin-indisponible", contexteParent());

        assertFalse(html.contains("th:text"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("th:if"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("${"), "aucune expression ne doit rester telle quelle");
        assertTrue(html.contains("href=\"/portail-parent\""),
            "le lien de retour doit etre resolu en une vraie adresse");
    }

    /**
     * Le cas limite : un parent ouvre le bulletin d'un enfant qui vient d'etre retire, ou
     * le modele arrive incomplet. La page doit rester lisible plutot que d'afficher une
     * erreur de gabarit par-dessus une situation deja confuse.
     */
    @Test
    @DisplayName("tient debout meme sans eleve ni nom d'ecole")
    void tientDeboutMemeSansEleveNiNomDEcole() {
        WebContext c = contexteWeb();
        c.setVariable("trimestre", 1);

        String html = rendre("bulletin-indisponible", c);

        assertTrue(html.contains("Bulletin pas encore disponible"));
        assertTrue(html.contains("trimestre 1"));
        assertFalse(html.contains("null"), "aucun « null » ne doit s'afficher au parent");
    }
}
