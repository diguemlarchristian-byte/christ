package holyflame.administration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Quels fichiers televerses s'affichent sans compte.
 *
 * {@code UploadController} sert n'importe quel chemin sous {@code /uploads}, sans regarder
 * qui demande. Tant que {@code "/uploads/**"} figurait dans la liste publique de
 * SecurityConfig, cela comprenait les bulletins de paie du personnel, les justificatifs
 * d'absence, les dossiers d'inscription et les pieces jointes de messagerie : lisibles par
 * quiconque connaissait l'URL, sans aucun compte. Les noms en UUID les rendaient difficiles
 * a deviner, mais une URL qui fuite — un cache, un historique, un lien transfere — restait
 * un laissez-passer definitif que rien ne permettait de revoquer.
 *
 * Le danger n'etait pas visible : la regle tenait en six caracteres au milieu d'une liste de
 * feuilles de style et de polices. Ce test la rend explicite, et oblige a motiver toute
 * categorie qu'on voudrait rendre publique.
 */
@DisplayName("Fichiers televerses accessibles sans compte")
class FichiersTeleversesPublicsTest {

    private static final Path SOURCES =
        Paths.get("src", "main", "java", "holyflame", "administration");
    private static final Path CONFIG_SECURITE =
        SOURCES.resolve(Paths.get("config", "SecurityConfig.java"));

    /**
     * Les seules categories qui doivent s'afficher sans compte, avec leur raison.
     *
     * Toute addition ici expose des fichiers a l'Internet entier : elle doit s'accompagner
     * de sa justification, et non arriver par commodite parce qu'une image ne s'affichait pas.
     */
    private static final Set<String> PUBLICS_ATTENDUS = Set.of(
        // Logo de l'ecole : page de connexion, en-tete du site vitrine, courriels sortants.
        // Il s'affiche necessairement avant toute authentification.
        "logos",
        // Images du site vitrine de l'ecole (/ecole/**), qui est public par definition :
        // photo d'accueil, galerie, actualites, trombinoscope de l'equipe.
        "site-public"
    );

    /** Categories dont le contenu ne doit jamais sortir sans compte, quoi qu'il arrive. */
    private static final Set<String> JAMAIS_PUBLIQUES = Set.of(
        "bulletins-paie",  // bulletins de paie du personnel
        "absences",        // justificatifs d'absence, souvent medicaux
        "eleve",           // pieces du dossier d'inscription d'un eleve
        "personnel",       // pieces du dossier d'un employe
        "depenses",        // justificatifs comptables
        "archives",        // archives de l'etablissement
        "messagerie",      // pieces jointes des messages prives
        "devoirs",         // enonces, et surtout les copies rendues par les eleves
        "programmes"       // progressions et syllabus : ils appartiennent a l'ecole
    );

    private String configSecurite() throws IOException {
        return Files.readString(CONFIG_SECURITE, StandardCharsets.UTF_8);
    }

    /** Les prefixes de /uploads declares publics dans SecurityConfig. */
    private Set<String> prefixesPublics() throws IOException {
        Set<String> prefixes = new TreeSet<>();
        Matcher m = Pattern.compile("\"/uploads/([a-z0-9-]+)/\\*\\*\"").matcher(configSecurite());
        while (m.find()) prefixes.add(m.group(1));
        return prefixes;
    }

    /**
     * Les categories reellement utilisees dans le code, lues a la source.
     *
     * Deduites des appels plutot qu'enumerees a la main : une categorie ajoutee demain
     * apparait ici toute seule, et le test reclame alors une decision a son sujet.
     */
    private Set<String> categoriesUtilisees() throws IOException {
        Set<String> categories = new TreeSet<>();
        Pattern parStore = Pattern.compile(
            "\\.store\\(\\s*[A-Za-z0-9_.()]+\\s*,\\s*\"([a-z0-9-]+)");
        // storeBytes(contenu, extension, sousDossier) : la categorie est le TROISIEME argument,
        // le deuxieme etant l'extension du fichier produit.
        Pattern parStoreBytes = Pattern.compile(
            "\\.storeBytes\\(\\s*[A-Za-z0-9_.()]+\\s*,\\s*\"[a-z0-9]+\"\\s*,\\s*\"([a-z0-9-]+)");

        try (Stream<Path> fichiers = Files.walk(SOURCES)) {
            for (Path f : fichiers.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(f, StandardCharsets.UTF_8);
                for (Pattern p : new Pattern[] { parStore, parStoreBytes }) {
                    Matcher m = p.matcher(source);
                    while (m.find()) categories.add(m.group(1));
                }
            }
        }
        return categories;
    }

    /**
     * La regle fourre-tout, celle qui ouvrait tout. Elle ne doit jamais revenir : elle se
     * reecrit en une seconde, et elle rouvre d'un coup tout ce que les autres tests gardent.
     */
    @Test
    @DisplayName("aucune regle n'ouvre /uploads en entier")
    void aucuneRegleNOuvreUploadsEnEntier() throws IOException {
        assertFalse(configSecurite().contains("\"/uploads/**\""),
            "« /uploads/** » ouvre bulletins de paie, justificatifs medicaux et dossiers "
            + "d'eleves a quiconque connait l'URL. Ouvrez la categorie precise qui en a "
            + "besoin, et dites pourquoi dans PUBLICS_ATTENDUS.");
    }

    @Test
    @DisplayName("seuls le logo et le site vitrine s'affichent sans compte")
    void seulsLeLogoEtLeSiteVitrineSAffichentSansCompte() throws IOException {
        assertEquals(new TreeSet<>(PUBLICS_ATTENDUS), prefixesPublics(),
            "la liste des fichiers televerses publics a change. Si c'est voulu, ajoutez la "
            + "categorie a PUBLICS_ATTENDUS avec la raison ; sinon, retirez la regle de "
            + "SecurityConfig.");
    }

    @Test
    @DisplayName("rien de sensible ne figure parmi les categories publiques")
    void rienDeSensibleNeFigureParmiLesCategoriesPubliques() throws IOException {
        Set<String> fuites = new TreeSet<>(prefixesPublics());
        fuites.retainAll(JAMAIS_PUBLIQUES);

        assertTrue(fuites.isEmpty(),
            "ces categories contiennent des donnees personnelles et sont pourtant ouvertes "
            + "sans compte : " + fuites);
    }

    /**
     * Une regle qui ne correspond a aucune categorie reelle est soit une faute de frappe —
     * et les images ne s'affichent pas —, soit le vestige d'une categorie supprimee. Dans
     * les deux cas elle ne doit pas rester a trainer dans la liste publique.
     */
    @Test
    @DisplayName("chaque regle publique designe une categorie qui existe")
    void chaqueReglePubliqueDesigneUneCategorieQuiExiste() throws IOException {
        Set<String> orphelines = new TreeSet<>(prefixesPublics());
        orphelines.removeAll(categoriesUtilisees());

        assertTrue(orphelines.isEmpty(),
            "aucun code ne range de fichier dans ces categories, pourtant ouvertes : "
            + orphelines + ". Faute de frappe dans SecurityConfig, ou regle devenue inutile ?");
    }

    /**
     * Le filet : toute categorie nouvelle doit etre rangee d'un cote ou de l'autre. Sans ce
     * test, une categorie ajoutee dans six mois n'apparaitrait nulle part, et personne ne se
     * poserait la question de son exposition.
     */
    @Test
    @DisplayName("toute categorie est classee publique ou sensible")
    void touteCategorieEstClasseePubliqueOuSensible() throws IOException {
        Set<String> nonClassees = new TreeSet<>(categoriesUtilisees());
        nonClassees.removeAll(PUBLICS_ATTENDUS);
        nonClassees.removeAll(JAMAIS_PUBLIQUES);

        assertTrue(nonClassees.isEmpty(),
            "ces categories de fichiers televerses n'ont ete classees nulle part : "
            + nonClassees + ". Ajoutez-les a PUBLICS_ATTENDUS (avec la raison) ou a "
            + "JAMAIS_PUBLIQUES.");
    }
}
