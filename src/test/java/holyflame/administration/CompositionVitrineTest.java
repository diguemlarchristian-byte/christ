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
import java.util.ArrayList;
import java.util.List;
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

    /**
     * Le centrage reel du haut de page, par-dela la classe posee dessus.
     *
     * INSTITUTION centre sa composition avec « text-center ». Mais text-center centre le
     * texte DANS une boite : il n'a aucun effet sur les enfants d'un conteneur flex, ni sur
     * une boite a largeur maximale, qui reste plaquee a gauche. La ligne des chiffres de
     * l'ecole est sortie decentree pour cette raison exactement, et aucun test ne l'a vue —
     * il a fallu une capture d'ecran. Ce test-ci ferme la porte.
     */
    @Nested
    @DisplayName("Le centrage de la composition INSTITUTION")
    class Centrage {

        private static final Path ACCUEIL =
            Paths.get("src", "main", "resources", "templates", "site-public-accueil.html");

        /** Les conteneurs du haut de page : les balises div et p qui portent la classe flex. */
        private static final Pattern CONTENEUR_FLEX =
            Pattern.compile("<(?:div|p)\\s[^>]*class=\"[^\"]*\\bflex\\b[^\"]*\"[^>]*>", Pattern.DOTALL);

        /** Les boites a largeur maximale, qui ne se centrent qu'avec mx-auto. */
        private static final Pattern BOITE_ETROITE =
            Pattern.compile("<(?:div|p)\\s[^>]*class=\"[^\"]*max-w-\\[[^>]*>", Pattern.DOTALL);

        @Test
        @DisplayName("tout conteneur flex du haut de page se recentre en INSTITUTION")
        void toutConteneurFlexSeRecentre() throws IOException {
            for (String balise : conteneurs(CONTENEUR_FLEX)) {
                assertTrue(
                    balise.contains("justify-center") || balise.contains("items-center"),
                    "ce conteneur flex du haut de page ne se recentre pas quand la composition "
                    + "est INSTITUTION : text-center ne porte pas sur des elements flex, la "
                    + "ligne restera a gauche.\n" + extrait(balise));
            }
        }

        @Test
        @DisplayName("toute boite etroite du haut de page se recentre en INSTITUTION")
        void touteBoiteEtroiteSeRecentre() throws IOException {
            for (String balise : conteneurs(BOITE_ETROITE)) {
                assertTrue(balise.contains("mx-auto"),
                    "cette boite a largeur maximale restera plaquee a gauche dans une "
                    + "composition centree : il lui faut mx-auto.\n" + extrait(balise));
            }
        }

        /**
         * Les balises ouvrantes du haut de page seulement. Le reste de la page n'est jamais
         * centre, et l'y soumettre ferait crier le test pour rien — un test qui crie au loup,
         * on apprend a l'ignorer.
         */
        private List<String> conteneurs(Pattern motif) throws IOException {
            String source = Files.readString(ACCUEIL, StandardCharsets.UTF_8);
            int debut = source.indexOf("<section class=\"relative isolate overflow-hidden\"");
            assertTrue(debut > 0, "le haut de page est introuvable dans le gabarit");
            int fin = source.indexOf("</section>", debut);
            String haut = source.substring(debut, fin);

            List<String> trouves = new ArrayList<>();
            Matcher m = motif.matcher(haut);
            while (m.find()) trouves.add(m.group());
            assertTrue(!trouves.isEmpty(), "aucun conteneur a verifier : le motif ne mord plus");
            return trouves;
        }

        private String extrait(String balise) {
            return balise.length() > 400 ? balise.substring(0, 400) + " ..." : balise;
        }
    }

    private static int compter(String source, String motif) {
        Matcher m = Pattern.compile(motif).matcher(source);
        int n = 0;
        while (m.find()) n++;
        return n;
    }
}
