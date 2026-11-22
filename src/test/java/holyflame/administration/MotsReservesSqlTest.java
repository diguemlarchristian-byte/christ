package holyflame.administration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Un champ d'entite qui porte un mot reserve de SQL, et la fonctionnalite meurt en silence.
 *
 * CritereAdmission declarait « private String precision ». PRECISION est un mot reserve de
 * MySQL : le CREATE TABLE echouait. Hibernate journalisait l'echec, puis demarrait quand
 * meme. La table n'existait donc pas, l'ecran de la grille d'admission renvoyait 500 a
 * chaque ouverture, et rien au demarrage ne disait que la fonctionnalite etait morte.
 *
 * Trois raisons pour lesquelles personne ne l'a vu pendant des semaines :
 *
 *   — H2 ne reserve pas ce mot. Tout le travail de test et de captures tournait sur H2,
 *     ou la table se creait sans broncher.
 *   — Les 298 tests passaient : aucun ne persistait un critere sur MySQL.
 *   — L'echec est journalise en WARN au milieu de deux cents lignes de demarrage, puis
 *     l'application repond normalement. Rien ne ressemble moins a une panne.
 *
 * Ce test relit chaque entite et refuse un champ dont le nom est un mot reserve, sauf s'il
 * porte un @Column(name = ...) qui le renomme. Il tourne sans base : il attrape le defaut
 * a la compilation des tests, pas au premier clic d'une secretaire.
 */
@DisplayName("Mots reserves SQL dans les noms de colonnes")
class MotsReservesSqlTest {

    private static final Path MODELES =
        Paths.get("src", "main", "java", "holyflame", "administration", "model");

    /**
     * Mots RESERVES de MySQL 8 susceptibles d'etre choisis comme nom de champ en Java.
     *
     * La liste complete en compte plus de deux cents, dont la plupart ne risquent rien
     * (SELECT, WHERE). On ne garde ici que ceux qu'un developpeur ecrirait naturellement
     * pour nommer une propriete metier.
     *
     * DATE, TIME, TIMESTAMP, TEXT, YEAR, LEVEL n'y figurent pas, et c'est voulu : MySQL les
     * classe en mots-cles NON reserves, utilisables tels quels comme identifiants. Ce depot
     * en apporte la preuve — cinq entites declarent un champ « date » (Absence,
     * EvenementCalendrier, JournalAction, MouvementInventaire, Retard), leurs tables se
     * creent sans erreur, et seule criteres_admission a echoue. Les ajouter ici ferait
     * echouer ce test sur cinq faux positifs, ce qui apprendrait a l'equipe a l'ignorer.
     */
    private static final Set<String> RESERVES = Set.of(
        "precision", "order", "group", "key", "index", "range", "rank", "system",
        "usage", "interval", "condition", "lines", "option", "read", "write",
        "partition", "signal", "leading", "trailing", "cursor", "schema",
        "table", "column", "constraint", "check", "default", "primary",
        "foreign", "references", "grant", "revoke", "match", "natural", "using",
        "values", "rows", "row", "cascade", "restrict", "integer", "float",
        "double", "decimal", "numeric", "char", "varchar", "binary", "blob");

    /** « private <Type> <nom>; » — la declaration d'un champ d'entite. */
    private static final Pattern CHAMP = Pattern.compile(
        "private\\s+[A-Za-z0-9_.<>,\\[\\]\\s]+?\\s+([a-zA-Z][a-zA-Z0-9_]*)\\s*(?:=[^;]*)?;");

    @Test
    @DisplayName("aucun champ d'entite ne porte un mot reserve sans alias de colonne")
    void aucunChampNePorteUnMotReserveSansAlias() throws IOException {
        List<String> fautifs = new ArrayList<>();

        try (Stream<Path> fichiers = Files.walk(MODELES)) {
            for (Path fichier : fichiers.filter(f -> f.toString().endsWith(".java")).toList()) {
                String source = Files.readString(fichier, StandardCharsets.UTF_8);
                if (!source.contains("@Entity")) continue;

                Matcher m = CHAMP.matcher(source);
                while (m.find()) {
                    String nom = m.group(1);
                    if (!RESERVES.contains(nom.toLowerCase())) continue;
                    if (porteUnAlias(source, m.start())) continue;
                    fautifs.add(fichier.getFileName() + " : " + nom);
                }
            }
        }

        assertTrue(fautifs.isEmpty(),
            "Ces champs portent un mot reserve de SQL et n'ont pas de @Column(name = ...). "
            + "Le CREATE TABLE echouera sur MySQL, Hibernate demarrera quand meme, et la "
            + "fonctionnalite renverra 500 sans que rien ne l'annonce : " + fautifs);
    }

    /**
     * Le champ est-il precede d'un @Column qui lui donne un autre nom de colonne ?
     *
     * On ne remonte que les quatre cents caracteres qui precedent, soit largement de quoi
     * couvrir l'annotation et son commentaire, sans risquer d'attraper celle du champ d'avant.
     */
    private boolean porteUnAlias(String source, int positionDuChamp) {
        String avant = source.substring(Math.max(0, positionDuChamp - 400), positionDuChamp);
        int derniereAnnotation = avant.lastIndexOf("@Column");
        if (derniereAnnotation < 0) return false;
        // Rien d'autre ne doit separer l'annotation du champ qu'un commentaire ou des blancs.
        String entreDeux = avant.substring(derniereAnnotation);
        if (entreDeux.contains(";")) return false;
        return entreDeux.contains("name");
    }

    @Test
    @DisplayName("le critere d'admission garde son alias de colonne")
    void leCritereDAdmissionGardeSonAlias() throws IOException {
        String source = Files.readString(
            MODELES.resolve("CritereAdmission.java"), StandardCharsets.UTF_8);

        assertTrue(source.contains("name = \"precision_critere\""),
            "Le champ precision de CritereAdmission doit garder son @Column(name = "
            + "\"precision_critere\"). Sans lui, PRECISION etant reserve en MySQL, la table "
            + "criteres_admission n'est pas creee et la grille d'admission renvoie 500.");
    }
}
