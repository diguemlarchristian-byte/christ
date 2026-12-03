package holyflame.administration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La lisibilite du menu lateral.
 *
 * Le menu est peint sur la couleur sombre de l'etablissement. Un texte dont la couleur ne
 * vient pas de la bonne famille de jetons y disparait, et personne ne s'en plaint : on
 * suppose que c'est voulu.
 *
 * Le nom du produit a ainsi passe des mois a 1,2 de contraste — pour un minimum exige de
 * 4,5. Il etait litteralement invisible en haut du premier ecran, parce qu'un seul gabarit
 * sur tous ceux du projet employait « text-on-primary-fixed », un jeton prevu pour un fond
 * clair. Mesure au pixel apres correction : 14,3.
 *
 * Ce test ne mesure pas le contraste — il faudrait un navigateur. Il ferme les deux portes
 * par lesquelles le defaut est entre : un jeton etranger au fond sombre, et une opacite
 * assez basse pour effacer le texte.
 */
@DisplayName("Lisibilite du menu lateral")
class ContrasteMenuLateralTest {

    private static final Path FRAGMENTS = Paths.get("src", "main", "resources", "templates", "fragments");

    /** Les familles de jetons dont la couleur est prevue pour le fond sombre du menu. */
    private static final Pattern COULEUR_DE_TEXTE =
        Pattern.compile("\\btext-(on-[a-z-]+|white|black|[a-z]+-\\d{3})(/\\d{1,3})?\\b");

    private static final List<String> FAMILLES_ADMISES =
        List.of("on-tertiary", "on-tertiary-container", "on-primary-container", "white");

    /**
     * 70 % : en dessous, un gris clair sur le bleu de l'etablissement passe sous 4,5 pour du
     * texte de 12 pixels — la taille des etiquettes de section. Mesure, pas estime.
     */
    private static final int OPACITE_MINIMALE = 70;

    /**
     * Une couleur etrangere au fond sombre reste permise la ou l'element pose son propre
     * fond : c'est le cas de la ligne active du menu, qui s'eclaircit sous le texte. La
     * premiere version de ce test l'ignorait et signalait vingt-six lignes parfaitement
     * lisibles — un test qui crie au loup, on apprend a l'ignorer.
     */
    @Test
    @DisplayName("un texte sans fond a lui n'emploie que les couleurs du fond sombre")
    void unTexteSansFondALuiNEmploieQueLesCouleursDuFondSombre() throws IOException {
        List<String> fautes = new ArrayList<>();

        for (Path fragment : menusLateraux()) {
            for (String groupe : groupesDeClasses(Files.readString(fragment, StandardCharsets.UTF_8))) {
                if (groupe.contains("bg-")) continue;

                Matcher m = COULEUR_DE_TEXTE.matcher(groupe);
                while (m.find()) {
                    if (FAMILLES_ADMISES.contains(m.group(1))) continue;
                    fautes.add("  " + fragment.getFileName() + " : « text-" + m.group(1)
                               + " » sans fond a lui. Pose sur le bleu du menu, ce texte sera "
                               + "illisible — le nom du produit y est reste a 1,2 de contraste.");
                }
            }
        }

        assertTrue(fautes.isEmpty(),
            "Un menu lateral emploie une couleur de texte etrangere a son fond.\n"
            + String.join("\n", fautes));
    }

    /**
     * Les listes de classes, une par une.
     *
     * Un th:class porte souvent deux listes dans une condition — l'une pour la ligne active,
     * l'autre pour les autres — et chacune a son propre fond. Les apostrophes de Thymeleaf
     * les separent ; un class= ordinaire n'en forme qu'une.
     */
    private static List<String> groupesDeClasses(String source) {
        List<String> groupes = new ArrayList<>();
        Matcher attribut = Pattern.compile("\\b(?:th:)?class\\s*=\\s*\"([^\"]*)\"").matcher(source);
        while (attribut.find()) {
            String valeur = attribut.group(1);
            if (!valeur.contains("'")) { groupes.add(valeur); continue; }
            Matcher branche = Pattern.compile("'([^']*)'").matcher(valeur);
            while (branche.find()) groupes.add(branche.group(1));
        }
        return groupes;
    }

    @Test
    @DisplayName("aucun texte du menu n'est efface par une opacite trop basse")
    void aucunTexteDuMenuNEstEffaceParUneOpaciteTropBasse() throws IOException {
        List<String> fautes = new ArrayList<>();

        for (Path fragment : menusLateraux()) {
            String source = Files.readString(fragment, StandardCharsets.UTF_8);
            Matcher m = COULEUR_DE_TEXTE.matcher(source);
            while (m.find()) {
                if (m.group(2) == null) continue;
                int opacite = Integer.parseInt(m.group(2).substring(1));
                if (opacite >= OPACITE_MINIMALE) continue;
                fautes.add("  " + fragment.getFileName() + " : « " + m.group()
                           + " » tombe sous " + OPACITE_MINIMALE + " % d'opacite. A 12 pixels "
                           + "sur le fond du menu, le texte passe sous le minimum lisible.");
            }
        }

        assertTrue(fautes.isEmpty(),
            "Un texte du menu lateral est efface par son opacite.\n" + String.join("\n", fautes));
    }

    /** Les barres laterales et leurs listes de liens, pour tous les roles. */
    private static List<Path> menusLateraux() throws IOException {
        try (Stream<Path> f = Files.list(FRAGMENTS)) {
            List<Path> trouves = f
                .filter(p -> p.getFileName().toString().matches("(sidebar|nav-links)-.*\\.html"))
                .sorted()
                .toList();
            assertTrue(trouves.size() >= 4,
                "les menus lateraux sont introuvables : le test ne verifie plus rien");
            return trouves;
        }
    }
}
