package holyflame.administration;

import holyflame.administration.model.Classe;
import holyflame.administration.model.Eleve;
import holyflame.administration.model.Matiere;
import holyflame.administration.model.Note;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le rendu reel de l'ecran de saisie des notes de l'enseignant, en mode grille.
 *
 * Les enseignants remplissaient une colonne, revenaient au filtre, changeaient le type,
 * recommencaient. La grille montre Devoir 1, Devoir 2, Devoir 3 si l'etablissement en
 * autorise trois, et la composition, sur la meme ligne que l'eleve.
 *
 * Le gabarit fait plus de mille lignes et imbrique deux boucles (eleves x colonnes) : une
 * expression fausse ne se verrait qu'a l'execution, devant une classe entiere a saisir.
 */
@DisplayName("La saisie des notes en grille")
class SaisieNotesGrilleRenduTest {

    private static final LocalDate AUJOURD_HUI = LocalDate.of(2026, 12, 21);

    private String rendre(WebContext contexte) {
        FileTemplateResolver resolveur = new FileTemplateResolver();
        resolveur.setPrefix("src/main/resources/templates/");
        resolveur.setSuffix(".html");
        resolveur.setTemplateMode(TemplateMode.HTML);
        resolveur.setCharacterEncoding("UTF-8");
        resolveur.setCacheable(false);

        SpringTemplateEngine moteur = new SpringTemplateEngine();
        moteur.setTemplateResolver(resolveur);
        return moteur.process("notes-saisie-enseignant", contexte);
    }

    private Eleve eleve(Long id, String nom, String prenom, String matricule, Classe classe) {
        Eleve e = new Eleve();
        e.setId(id);
        e.setNom(nom);
        e.setPrenom(prenom);
        e.setMatricule(matricule);
        e.setClasse(classe);
        return e;
    }

    private Note note(double valeur, String type) {
        Note n = new Note();
        n.setValeur(valeur);
        n.setType(type);
        n.setTrimestre(1);
        return n;
    }

    private List<Map<String, String>> colonnes(int nbDevoirs) {
        List<Map<String, String>> colonnes = new ArrayList<>();
        String[] types = { Note.TYPE_DEVOIR, Note.TYPE_DEVOIR2, Note.TYPE_DEVOIR3 };
        for (int i = 0; i < nbDevoirs; i++) {
            colonnes.add(Map.of("cle", types[i], "libelle", "Devoir " + (i + 1)));
        }
        colonnes.add(Map.of("cle", Note.TYPE_EXAMEN, "libelle", "Composition"));
        return colonnes;
    }

    /**
     * Le contexte que prepare {@code populerContexteGrille}, reproduit a l'identique.
     *
     * @param nbDevoirs 2 ou 3, selon NB_DEVOIRS_PAR_TRIMESTRE
     */
    private WebContext contexteGrille(int nbDevoirs) {
        JakartaServletWebApplication application =
            JakartaServletWebApplication.buildApplication(new MockServletContext());
        WebContext c = new WebContext(
            application.buildExchange(new MockHttpServletRequest(), new MockHttpServletResponse()),
            Locale.FRENCH);

        Classe classe = new Classe();
        classe.setId(1L);
        classe.setNom("6ème A");
        classe.setAnneeScolaire("2026-2027");

        Matiere matiere = new Matiere();
        matiere.setId(1L);
        matiere.setNom("Mathématiques");
        matiere.setCoefficient(4.0);

        List<Eleve> eleves = List.of(
            eleve(10L, "KONAN", "Amara", "HF-2026-001", classe),
            eleve(11L, "DIALLO", "Fatima", "HF-2026-002", classe));

        List<Map<String, String>> colonnes = colonnes(nbDevoirs);

        // Amara a deja son devoir 1 et sa composition ; Fatima n'a rien.
        Map<Long, Map<String, Note>> notesGrille = new HashMap<>();
        Map<String, Note> dAmara = new HashMap<>();
        dAmara.put(Note.TYPE_DEVOIR, note(14.5, Note.TYPE_DEVOIR));
        dAmara.put(Note.TYPE_EXAMEN, note(12.0, Note.TYPE_EXAMEN));
        notesGrille.put(10L, dAmara);

        Map<String, LocalDate> dateParType = new HashMap<>();
        Map<String, Double> coefficientParType = new HashMap<>();
        Map<String, Integer> nbParType = new HashMap<>();
        for (Map<String, String> colonne : colonnes) {
            dateParType.put(colonne.get("cle"), AUJOURD_HUI);
            coefficientParType.put(colonne.get("cle"), 4.0);
            nbParType.put(colonne.get("cle"), 0);
        }

        c.setVariable("modeGrille", true);
        c.setVariable("colonnesGrille", colonnes);
        c.setVariable("notesGrille", notesGrille);
        c.setVariable("dateParType", dateParType);
        c.setVariable("coefficientParType", coefficientParType);
        c.setVariable("titreParType", new HashMap<String, String>());
        c.setVariable("nbParType", nbParType);
        c.setVariable("eleves", eleves);
        c.setVariable("matiere", matiere);
        c.setVariable("classe", classe);
        c.setVariable("classes", List.of(classe));
        c.setVariable("matieres", List.of(matiere));
        c.setVariable("selectedMatiereId", 1L);
        c.setVariable("selectedClasseId", 1L);
        c.setVariable("selectedTrimestre", 1);
        c.setVariable("selectedType", "GRILLE");
        c.setVariable("selectedCoefficient", 4.0);
        c.setVariable("selectedDate", AUJOURD_HUI);
        c.setVariable("nbNotesSaisies", 2L);
        c.setVariable("nbCasesGrille", (long) eleves.size() * colonnes.size());
        c.setVariable("isEnseignant", true);
        c.setVariable("matiereToClasses", Map.of(1L, List.of(1L)));
        return c;
    }

    @Test
    @DisplayName("se rend sans erreur et affiche une colonne par évaluation")
    void seRendSansErreurEtAfficheUneColonneParEvaluation() {
        String html = rendre(contexteGrille(2));

        assertTrue(html.contains("Devoir 1"), "la premiere note");
        assertTrue(html.contains("Devoir 2"), "la deuxieme note");
        assertTrue(html.contains("Composition"), "la note de composition");
        assertTrue(html.contains("KONAN Amara"), "les eleves doivent etre listes");
        assertTrue(html.contains("DIALLO Fatima"));
    }

    /**
     * Le coeur de la demande : plus d'aller-retour par le filtre. Chaque eleve a autant de
     * cases que d'evaluations, nommees pour que le serveur les retrouve.
     */
    @Test
    @DisplayName("donne à chaque élève une case par évaluation")
    void donneAChaqueEleveUneCaseParEvaluation() {
        String html = rendre(contexteGrille(2));

        for (String type : List.of("DEVOIR", "DEVOIR2", "EXAMEN")) {
            for (Long eleveId : List.of(10L, 11L)) {
                assertTrue(html.contains("name=\"note_" + type + "_" + eleveId + "\""),
                    "la case " + type + " de l'eleve " + eleveId + " doit exister");
            }
        }
        assertFalse(html.contains("name=\"note_DEVOIR3_10\""),
            "pas de troisieme devoir quand l'etablissement n'en autorise que deux");
    }

    /**
     * « Si dans les paramètres c'est activé 3 notes, ils veulent aussi voir automatiquement
     * les 3 notes. » NB_DEVOIRS_PAR_TRIMESTRE commande la grille.
     */
    @Test
    @DisplayName("ajoute le troisième devoir quand l'établissement en autorise trois")
    void ajouteLeTroisiemeDevoirQuandLEtablissementEnAutoriseTrois() {
        String html = rendre(contexteGrille(3));

        assertTrue(html.contains("Devoir 3"), "le troisieme devoir doit apparaitre");
        assertTrue(html.contains("name=\"note_DEVOIR3_10\""));
        assertTrue(html.contains("Composition"), "la composition reste la derniere colonne");
    }

    /** Une note deja saisie doit se retrouver dans sa case, pas obliger a tout ressaisir. */
    @Test
    @DisplayName("pré-remplit les notes déjà saisies")
    void preRemplitLesNotesDejaSaisies() {
        String html = rendre(contexteGrille(2));

        assertTrue(html.contains("name=\"note_DEVOIR_10\" value=\"14.5\"")
                || html.contains("value=\"14.5\""),
            "le devoir 1 d'Amara doit etre pre-rempli");
        assertTrue(html.contains("value=\"12.0\""), "sa composition aussi");
    }

    /**
     * Un devoir et une composition ne se passent pas le meme jour et ne pesent pas le meme
     * poids : chaque colonne porte sa date et son coefficient.
     */
    @Test
    @DisplayName("donne à chaque colonne sa date et son coefficient")
    void donneAChaqueColonneSaDateEtSonCoefficient() {
        String html = rendre(contexteGrille(2));

        assertTrue(html.contains("name=\"date_DEVOIR\""));
        assertTrue(html.contains("name=\"date_EXAMEN\""));
        assertTrue(html.contains("name=\"coefficient_DEVOIR2\""));
        assertTrue(html.contains("2026-12-21"), "la date doit etre pre-remplie");
    }

    /**
     * Le mot que l'enseignant cherche. « Publier » decrivait une decision qui ne lui
     * appartient plus : c'est l'administration qui ouvre les notes aux familles.
     */
    @Test
    @DisplayName("le bouton dit « Enregistrer », pas « Publier »")
    void leBoutonDitEnregistrerPasPublier() {
        String html = rendre(contexteGrille(2));

        assertTrue(html.contains("Enregistrer"), "le bouton doit dire Enregistrer");
        assertFalse(html.contains("Publier les notes"),
            "plus aucun bouton ne doit promettre de publier");
        assertFalse(html.contains("> Publier<"), "ni sur telephone");
        assertTrue(html.contains("action=\"/notes/saisie/grille\""),
            "la grille s'enregistre par sa propre adresse");
    }

    /** Aucune expression ne doit rester telle quelle dans la page livree. */
    @Test
    @DisplayName("ne laisse aucun reste de gabarit")
    void neLaisseAucunResteDeGabarit() {
        String html = rendre(contexteGrille(3));

        assertFalse(html.contains("th:each"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("th:value"), "les attributs Thymeleaf doivent avoir ete consommes");
        assertFalse(html.contains("th:if"), "les attributs Thymeleaf doivent avoir ete consommes");
        // On ne peut pas chercher « ${ } » tout court : les scripts de pagination de cette page
        // emploient des gabarits JavaScript, « `... ${start + 1} ...` », qui en contiennent
        // legitimement. C'est l'inlining Thymeleaf non consomme qu'on traque.
        int reste = html.indexOf("[[${");
        assertFalse(reste >= 0, () -> "aucune expression Thymeleaf ne doit rester, or il subsiste : «"
            + html.substring(Math.max(0, reste - 120), Math.min(html.length(), reste + 120)) + "»");
    }

    /**
     * En grille, le formulaire d'une seule colonne ne doit pas coexister : deux formulaires
     * avec les memes champs enverraient deux fois la meme note, par deux chemins differents.
     */
    @Test
    @DisplayName("n'affiche pas en même temps la saisie d'une colonne seule")
    void nAffichePasEnMemeTempsLaSaisieDUneColonneSeule() {
        String html = rendre(contexteGrille(2));

        assertFalse(html.contains("id=\"grades-form\""),
            "le formulaire d'une colonne seule doit disparaitre en grille");
        assertFalse(html.contains("id=\"grades-form-mobile\""));
        assertTrue(html.contains("id=\"grille-form\""));
        assertTrue(html.contains("id=\"grille-form-mobile\""));
    }

    /**
     * L'autre moitie de l'ecran : la saisie d'une seule colonne, pour la participation et
     * les TP. Elle doit continuer a se rendre.
     *
     * Ce test comble le trou qui a laisse passer un defaut reel : les autres tests posaient
     * tous modeGrille a vrai, et le gabarit construit des expressions composees du genre
     * « eleves != null and modeGrille ». Hors grille l'attribut valait null, SpEL refusait de
     * le convertir en booleen, et l'enseignant recevait une page coupee en plein milieu.
     */
    @Test
    @DisplayName("rend aussi la saisie d'une seule colonne, modeGrille à faux")
    void rendAussiLaSaisieDUneSeuleColonneModeGrilleAFaux() {
        WebContext c = contexteGrille(2);
        c.setVariable("modeGrille", false);
        c.setVariable("selectedType", Note.TYPE_PARTICIPATION);
        c.setVariable("selectedTitre", "Participation orale");
        c.setVariable("noteParEleve", new HashMap<Long, Note>());

        String html = rendre(c);

        assertTrue(html.contains("id=\"grades-form\""),
            "le formulaire d'une colonne doit revenir hors grille");
        assertFalse(html.contains("id=\"grille-form\""), "et la grille disparaitre");
        assertTrue(html.contains("name=\"note_10\""), "une case par eleve, sans type dans le nom");
        assertTrue(html.contains("Participation orale"));
        assertTrue(html.contains("Enregistrer"), "le bouton garde le mot que l'enseignant cherche");
    }

    /**
     * Le cas ou modeGrille n'est pas pose du tout : c'est precisement ce que faisait le
     * code avant correction, et ce que ferait un nouveau chemin qui oublierait l'attribut.
     * Thymeleaf doit traiter l'absence comme « pas de grille », pas comme une erreur.
     */
    @Test
    @DisplayName("ne tombe pas si modeGrille n'est pas renseigné")
    void neTombePasSiModeGrilleNEstPasRenseigne() {
        WebContext c = contexteGrille(2);
        c.setVariable("modeGrille", null);
        c.setVariable("selectedType", Note.TYPE_TP);
        c.setVariable("noteParEleve", new HashMap<Long, Note>());

        String html = rendre(c);

        assertTrue(html.contains("Liste des élèves"), "la page doit se rendre entierement");
        assertTrue(html.contains("</html>"), "et aller jusqu'au bout, pas se couper en route");
    }

    /**
     * La progression doit compter les cases, pas les eleves : avec deux eleves et trois
     * colonnes, « 2 / 6 » dit la verite, « 2 / 2 » ferait croire que tout est saisi.
     */
    @Test
    @DisplayName("compte la progression sur les cases, pas sur les élèves")
    void compteLaProgressionSurLesCasesPasSurLesEleves() {
        String html = rendre(contexteGrille(2));

        assertTrue(html.contains("2 / 6 notes"),
            "deux eleves sur trois colonnes font six cases a remplir");
    }

    /**
     * Le menu de l'ecran de depart doit proposer la grille en premier, et les types isoles
     * ensuite : la demande est de ne plus avoir a y revenir pour la saisie courante, mais de
     * pouvoir y revenir pour la participation et les TP.
     *
     * Ce menu vit a l'etape 1, qui ne s'affiche que tant qu'aucune classe n'est chargee.
     */
    @Test
    @DisplayName("garde le menu pour la participation et les TP")
    void gardeLeMenuPourLaParticipationEtLesTp() {
        WebContext c = contexteGrille(2);
        c.setVariable("eleves", null);

        String html = rendre(c);

        assertTrue(html.contains("value=\"GRILLE\""), "la grille doit etre dans le menu");
        assertTrue(html.contains("value=\"PARTICIPATION\""), "la participation reste accessible");
        assertTrue(html.contains("value=\"TP\""), "les TP restent accessibles");
        assertEquals(2, html.split("value=\"GRILLE\"", -1).length - 1,
            "une fois sur telephone, une fois sur grand ecran");
        // La grille est la premiere option du menu, donc celle que le navigateur selectionne
        // sans rien demander : c'est la saisie de tous les jours.
        int positionGrille = html.indexOf("value=\"GRILLE\"");
        int positionDevoir = html.indexOf("value=\"DEVOIR\"");
        assertTrue(positionGrille < positionDevoir,
            "la grille doit etre proposee avant les types isoles");
    }
}
