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
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les accents du texte affiche.
 *
 * Les ecrans se sont ecrits sur plusieurs annees, et beaucoup sont partis sans accents :
 * « Gestion Academique », « Parametres », « Deconnexion », « TOTAL ELEVES ». Ce n'est pas un
 * detail. Un logiciel qu'on presente a une ecole, a un ministere ou a un financeur est juge
 * sur sa premiere page, et du francais mal ecrit coute la confiance avant qu'on ait regarde
 * ce que le logiciel sait faire.
 *
 * Ce test ne lit que ce qui s'affiche. Il ignore ce qui est du code — noms de variables,
 * classes, liens, identifiants —, le contenu des scripts, et les ligatures d'icones, ou
 * « arrow_back » doit rester tel quel sous peine de casser l'affichage.
 */
@DisplayName("Accents du texte affiche")
class AccentsTemplatesTest {

    private static final Path GABARITS = Paths.get("src", "main", "resources", "templates");

    /**
     * Les formes fautives et ce qu'il faut ecrire. Liste volontairement courte : elle ne
     * couvre que le vocabulaire courant des ecrans, pour que l'echec designe toujours une
     * vraie faute et reste lisible. Un test qui crie au loup, on apprend a l'ignorer.
     */
    private static final Map<String, String> FAUTES = Map.ofEntries(
        Map.entry("Parametres", "Paramètres"),
        Map.entry("Deconnexion", "Déconnexion"),
        Map.entry("Academique", "Académique"),
        Map.entry("Eleves", "Élèves"),
        Map.entry("Eleve", "Élève"),
        Map.entry("Matiere", "Matière"),
        Map.entry("Categorie", "Catégorie"),
        Map.entry("Periode", "Période"),
        Map.entry("Scolarite", "Scolarité"),
        Map.entry("Etablissement", "Établissement"),
        Map.entry("Annee", "Année"),
        Map.entry("Activite", "Activité"),
        Map.entry("PEDAGOGIE", "PÉDAGOGIE"),
        Map.entry("ELEVES", "ÉLÈVES"),
        Map.entry("ENREGISTREES", "ENREGISTRÉES"),
        Map.entry("Resume budgetaire", "Résumé budgétaire"),
        Map.entry("Deja regle", "Déjà réglé"));

    @Test
    @DisplayName("aucun ecran n'affiche de mot courant sans ses accents")
    void aucunEcranNAfficheDeMotCourantSansSesAccents() throws IOException {
        List<String> fautes = new ArrayList<>();

        try (Stream<Path> fichiers = Files.walk(GABARITS)) {
            for (Path fichier : fichiers.filter(f -> f.toString().endsWith(".html")).toList()) {
                String affiche = texteAffiche(Files.readString(fichier, StandardCharsets.UTF_8));
                for (Map.Entry<String, String> faute : FAUTES.entrySet()) {
                    if (contientLeMot(affiche, faute.getKey())) {
                        fautes.add("  " + GABARITS.relativize(fichier) + " : « " + faute.getKey()
                                   + " » devrait s'ecrire « " + faute.getValue() + " »");
                    }
                }
            }
        }

        assertTrue(fautes.isEmpty(),
            "Du texte affiche a l'ecran est ecrit sans ses accents. Un logiciel presente a une "
            + "ecole est juge sur sa premiere page.\n" + String.join("\n", fautes));
    }

    /** Le mot entier, pas une partie d'un autre mot : « Eleve » ne doit pas mordre « Eleves ». */
    private static boolean contientLeMot(String texte, String mot) {
        int i = texte.indexOf(mot);
        while (i >= 0) {
            boolean avantLibre = i == 0 || !Character.isLetter(texte.charAt(i - 1));
            int fin = i + mot.length();
            boolean apresLibre = fin >= texte.length() || !Character.isLetter(texte.charAt(fin));
            if (avantLibre && apresLibre) return true;
            i = texte.indexOf(mot, i + 1);
        }
        return false;
    }

    /**
     * Ne garde que ce qu'un visiteur lit : les noeuds de texte, et la valeur des attributs
     * faits pour etre lus. Tout le reste est du code.
     *
     * Deux pieges appris a la dure. Une balise peut contenir un « > » dans un attribut —
     * th:text="${n > 0 ? ...}" — et se faire couper en deux par un automate naif : la fin de
     * balise se cherche hors des guillemets. Et le contenu d'une icone est du texte sans en
     * etre : <span class="material-symbols-outlined">arrow_back</span>.
     */
    private static String texteAffiche(String source) {
        StringBuilder lisible = new StringBuilder();
        int i = 0, debutTexte = 0;
        boolean iconeEnCours = false;

        while (i < source.length()) {
            if (source.charAt(i) != '<') { i++; continue; }

            if (i > debutTexte && !iconeEnCours) lisible.append(source, debutTexte, i).append('\n');

            int stop;
            if (source.startsWith("<!--", i)) {
                int f = source.indexOf("-->", i);
                stop = f < 0 ? source.length() : f + 3;
                iconeEnCours = false;
            } else if (debuteUnBloc(source, i)) {
                stop = finDuBloc(source, i);
                iconeEnCours = false;
            } else {
                stop = finDeBalise(source, i);
                String balise = source.substring(i, stop);
                lisible.append(valeursLisibles(balise)).append('\n');
                iconeEnCours = balise.contains("material-symbols") || balise.contains("material-icons");
            }
            i = debutTexte = stop;
        }
        if (debutTexte < source.length() && !iconeEnCours) lisible.append(source.substring(debutTexte));
        return lisible.toString();
    }

    private static boolean debuteUnBloc(String s, int i) {
        String d = s.substring(i, Math.min(s.length(), i + 8)).toLowerCase();
        return d.startsWith("<script") || d.startsWith("<style");
    }

    private static int finDuBloc(String s, int i) {
        String nom = s.substring(i, Math.min(s.length(), i + 8)).toLowerCase().startsWith("<script")
            ? "</script" : "</style";
        int f = s.toLowerCase().indexOf(nom, i);
        if (f < 0) return s.length();
        int ferme = s.indexOf('>', f);
        return ferme < 0 ? s.length() : ferme + 1;
    }

    private static int finDeBalise(String s, int i) {
        char guillemet = 0;
        for (int j = i + 1; j < s.length(); j++) {
            char c = s.charAt(j);
            if (guillemet != 0) { if (c == guillemet) guillemet = 0; }
            else if (c == '"' || c == '\'') guillemet = c;
            else if (c == '>') return j + 1;
        }
        return s.length();
    }

    /**
     * Dans une balise, seules quelques valeurs s'adressent a un lecteur. Dans un attribut
     * Thymeleaf, seules les chaines entre apostrophes s'affichent : le reste est du code.
     */
    private static String valeursLisibles(String balise) {
        StringBuilder lu = new StringBuilder();
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("([:\\w-]+)\\s*=\\s*\"([^\"]*)\"").matcher(balise);
        while (m.find()) {
            String nom = m.group(1).toLowerCase();
            if (!LISIBLES.contains(nom)) continue;
            String valeur = m.group(2);
            if (nom.startsWith("th:")) {
                java.util.regex.Matcher chaines =
                    java.util.regex.Pattern.compile("'([^']*)'").matcher(valeur);
                while (chaines.find()) lu.append(chaines.group(1)).append(' ');
            } else {
                lu.append(valeur).append(' ');
            }
        }
        return lu.toString();
    }

    private static final java.util.Set<String> LISIBLES = java.util.Set.of(
        "th:text", "th:utext", "th:title", "th:placeholder", "th:alt", "th:aria-label",
        "title", "placeholder", "alt", "aria-label");
}
