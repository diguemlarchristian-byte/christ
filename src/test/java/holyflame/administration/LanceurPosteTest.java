package holyflame.administration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le lanceur du logiciel installe sur un poste.
 *
 * La meme archive part sur le serveur et dans l'installateur. C'est ce qu'on veut — un seul
 * artefact a construire et a tester — mais cela met un chemin de code de poste de travail
 * dans la trajectoire de demarrage du serveur. Ces tests gardent la frontiere.
 */
@DisplayName("Lanceur du logiciel sur un poste")
class LanceurPosteTest {

    @Nested
    @DisplayName("En service normal")
    class ServiceNormal {

        /**
         * Sans le drapeau, le lanceur ne doit poser aucun reglage. Un oubli ici enverrait le
         * serveur de production ecrire dans un fichier H2 au lieu de sa base, et le defaut ne
         * se verrait qu'une fois en ligne.
         */
        @Test
        @DisplayName("aucun reglage de poste ne traine dans le code de demarrage")
        void aucunReglageDePosteNeTraineDansLeCodeDeDemarrage() throws IOException {
            String source = Files.readString(
                Paths.get("src", "main", "java", "holyflame", "administration", "Lanceur.java"),
                StandardCharsets.UTF_8);

            int garde = source.indexOf("Boolean.getBoolean(DRAPEAU_POSTE)");
            assertTrue(garde > 0, "le drapeau qui distingue le poste du serveur a disparu");

            int premierReglage = source.indexOf("System.setProperty");
            assertTrue(premierReglage > garde,
                "un reglage est pose avant le test du drapeau : il s'appliquerait aussi au "
                + "serveur de production, qui ecrirait alors dans un fichier au lieu de sa "
                + "base de donnees.");
        }

        @Test
        @DisplayName("le drapeau est absent par defaut")
        void leDrapeauEstAbsentParDefaut() {
            assertFalse(Boolean.getBoolean(Lanceur.DRAPEAU_POSTE),
                "le mode poste ne doit jamais s'activer tout seul");
        }
    }

    @Nested
    @DisplayName("Le dossier des donnees")
    class DossierDesDonnees {

        /**
         * Jamais dans le dossier d'installation. Sous Program Files, Windows refuse
         * l'ecriture, et l'ecole decouvrirait le probleme en saisissant sa premiere note.
         */
        @Test
        @DisplayName("se place sous le profil de l'utilisateur")
        void sePlaceSousLeProfilDeLUtilisateur() {
            Path donnees = Lanceur.dossierDesDonnees();
            String chemin = donnees.toString().toLowerCase();

            assertFalse(chemin.contains("program files"),
                "les donnees iraient dans un dossier ou Windows refuse l'ecriture : " + donnees);
            assertTrue(donnees.isAbsolute(), "le chemin doit etre absolu : " + donnees);
            assertTrue(chemin.contains("edusystem"),
                "le dossier doit se reconnaitre au nom du logiciel : " + donnees);
        }
    }

    @Nested
    @DisplayName("Le premier acces")
    class PremierAcces {

        @Test
        @DisplayName("le mot de passe evite les caracteres qui se confondent")
        void leMotDePasseEviteLesCaracteresQuiSeConfondent() {
            for (int i = 0; i < 200; i++) {
                String m = Lanceur.motDePasseLisible();
                assertTrue(m.length() >= 12, "trop court pour etre serieux : " + m);
                for (char ambigu : new char[] { 'O', '0', 'l', '1', 'I' }) {
                    assertEquals(-1, m.indexOf(ambigu),
                        "« " + ambigu + " » se confond a la lecture, et ce mot de passe sera "
                        + "lu sur un ecran puis retape sur un autre : " + m);
                }
            }
        }

        @Test
        @DisplayName("deux installations ne partagent pas le meme mot de passe")
        void deuxInstallationsNePartagentPasLeMemeMotDePasse() {
            assertNotEquals(Lanceur.motDePasseLisible(), Lanceur.motDePasseLisible(),
                "un mot de passe fixe dans le logiciel ouvrirait toutes les ecoles a la fois");
        }

        @Test
        @DisplayName("le fichier dit ou se connecter et de changer le mot de passe")
        void leFichierDitOuSeConnecterEtDeChangerLeMotDePasse(@TempDir Path dossier) throws IOException {
            Lanceur.noterLesIdentifiants(dossier, "abcdefghijkmn");
            String texte = Files.readString(dossier.resolve("PREMIER ACCES.txt"), StandardCharsets.UTF_8);

            assertTrue(texte.contains("abcdefghijkmn"), "le mot de passe doit y figurer");
            assertTrue(texte.contains("@"), "l'adresse de connexion doit y figurer");
            assertTrue(texte.toLowerCase().contains("changez"),
                "quelqu'un qui lit ce fichier doit comprendre qu'il faut changer ce mot de "
                + "passe, pas le garder tel quel pendant trois ans");
        }

        /**
         * Sans marque d'ordre des octets, Windows ouvre un fichier UTF-8 comme du texte ANSI :
         * le premier caractere accentue devient une suite de symboles. La personne qui ouvre
         * le fichier pour y lire son mot de passe en conclut que le logiciel est casse.
         */
        @Test
        @DisplayName("les fichiers s'ouvrent proprement dans le Bloc-notes de Windows")
        void lesFichiersSOuvrentProprementDansLeBlocNotesDeWindows(@TempDir Path dossier) throws IOException {
            Lanceur.noterLesIdentifiants(dossier, "abcdefghijkmn");
            Lanceur.noterLAdresse(dossier, 8080);

            for (String nom : new String[] { "PREMIER ACCES.txt", "COMMENT OUVRIR.txt" }) {
                byte[] octets = Files.readAllBytes(dossier.resolve(nom));
                assertTrue(octets.length > 3, nom + " est vide");
                assertEquals((byte) 0xEF, octets[0], nom + " : marque UTF-8 absente");
                assertEquals((byte) 0xBB, octets[1], nom + " : marque UTF-8 incomplete");
                assertEquals((byte) 0xBF, octets[2], nom + " : marque UTF-8 incomplete");
            }
        }

        @Test
        @DisplayName("l'adresse du logiciel est notee a cote des donnees")
        void lAdresseDuLogicielEstNoteeACoteDesDonnees(@TempDir Path dossier) throws IOException {
            Lanceur.noterLAdresse(dossier, 8081);
            String texte = Files.readString(dossier.resolve("COMMENT OUVRIR.txt"), StandardCharsets.UTF_8);

            assertTrue(texte.contains("http://localhost:8081/"),
                "le port retenu doit figurer tel quel : il change d'un poste a l'autre");
            assertTrue(texte.toLowerCase().contains("sauvegard"),
                "l'ecole doit savoir que sauvegarder, c'est copier ce dossier");
        }
    }

    @Nested
    @DisplayName("Le port d'ecoute")
    class PortDEcoute {

        /**
         * Un poste de secretariat a souvent deja quelque chose sur 8080. Le message de Spring
         * dans ce cas ne veut rien dire pour la personne qui vient de double-cliquer.
         */
        @Test
        @DisplayName("un port occupe n'arrete pas le logiciel")
        void unPortOccupeNArretePasLeLogiciel() throws IOException {
            try (java.net.ServerSocket squatteur = new java.net.ServerSocket()) {
                squatteur.setReuseAddress(false);
                squatteur.bind(new java.net.InetSocketAddress("0.0.0.0", 8080), 1);

                int retenu = Lanceur.premierPortLibre();
                assertNotEquals(8080, retenu,
                    "le lanceur a retenu un port deja pris : le logiciel refuserait de demarrer");
                assertTrue(retenu > 0, "aucun port libre trouve");
            } catch (java.net.BindException dejaPris) {
                // 8080 est deja occupe par autre chose sur cette machine : le test ne peut
                // pas poser son propre squatteur, mais la verification reste valable.
                assertNotEquals(8080, Lanceur.premierPortLibre());
            }
        }
    }
}
