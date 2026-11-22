package holyflame.administration;

import holyflame.administration.model.SiteVitrine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La composition du haut de page : ce qui fait que deux ecoles ne se ressemblent pas.
 *
 * Deux couleurs et une police ne suffisaient pas. La structure restait la meme pour tout le
 * monde, et les sites se reconnaissaient a leur silhouette avant qu'on lise un mot. Le choix
 * de composition change ce que le visiteur voit en arrivant, pas seulement la teinte.
 */
@DisplayName("Composition du site vitrine")
class CompositionVitrineTest {

    @Nested
    @DisplayName("La composition tenable")
    class Effective {

        @Test
        @DisplayName("PHOTO sans photographie retombe sur AFFICHE")
        void photoSansPhotographieRetombeSurAffiche() {
            SiteVitrine site = new SiteVitrine();
            site.setComposition("PHOTO");
            site.setHeroImagePath(null);

            assertEquals("AFFICHE", site.getCompositionEffective(),
                "une ecole qui choisit la photo sans en televerser une doit obtenir un aplat "
                + "assume, pas un cadre vide");
        }

        @Test
        @DisplayName("PHOTO avec photographie reste PHOTO")
        void photoAvecPhotographieResteePhoto() {
            SiteVitrine site = new SiteVitrine();
            site.setComposition("PHOTO");
            site.setHeroImagePath("site-public/cour-de-recreation.jpg");

            assertEquals("PHOTO", site.getCompositionEffective());
        }

        @Test
        @DisplayName("AFFICHE reste AFFICHE meme si une photographie existe")
        void afficheResteAfficheMemeAvecPhotographie() {
            SiteVitrine site = new SiteVitrine();
            site.setComposition("AFFICHE");
            site.setHeroImagePath("site-public/cour-de-recreation.jpg");

            assertEquals("AFFICHE", site.getCompositionEffective(),
                "l'ecole a choisi de ne pas montrer sa photo en haut : on respecte son choix");
        }

        @Test
        @DisplayName("sans choix, le defaut se comporte comme PHOTO")
        void sansChoixLeDefautSeComporteCommePhoto() {
            SiteVitrine site = new SiteVitrine();
            site.setHeroImagePath("site-public/cour-de-recreation.jpg");

            assertEquals("PHOTO", site.getCompositionEffective());
        }
    }

    @Nested
    @DisplayName("Le reglage dans l'espace de l'ecole")
    class Reglage {

        private static final Path DESIGN =
            Paths.get("src", "main", "resources", "templates", "marketing-design.html");

        /**
         * L'ecran Design porte deux mises en page completes, une pour telephone et une pour
         * bureau. Un reglage ajoute a une seule des deux reste invisible la moitie du temps,
         * sans que rien ne le signale — c'est deja arrive avec la carte des demandes.
         */
        @Test
        @DisplayName("les trois compositions sont proposees dans les deux affichages")
        void lesTroisCompositionsSontProposeesDansLesDeuxAffichages() throws IOException {
            String source = Files.readString(DESIGN, StandardCharsets.UTF_8);

            for (String valeur : new String[] { "PHOTO", "AFFICHE", "INSTITUTION" }) {
                int occurrences = compter(source, "name=\"composition\"[^>]*value=\"" + valeur + "\"");
                assertEquals(2, occurrences,
                    "la composition " + valeur + " doit figurer deux fois : une pour "
                    + "l'affichage telephone, une pour l'affichage bureau. Trouvee "
                    + occurrences + " fois.");
            }
        }

        @Test
        @DisplayName("chaque groupe explique ce que le choix change")
        void chaqueGroupeExpliqueCeQueLeChoixChange() throws IOException {
            String source = Files.readString(DESIGN, StandardCharsets.UTF_8);

            assertTrue(source.contains("Ce que verra une famille en arrivant sur votre site."),
                "une secretaire qui coche une option doit savoir ce qu'elle change, sans "
                + "avoir a enregistrer pour le decouvrir");
        }
    }

    private static int compter(String source, String motif) {
        Matcher m = Pattern.compile(motif).matcher(source);
        int n = 0;
        while (m.find()) n++;
        return n;
    }
}
