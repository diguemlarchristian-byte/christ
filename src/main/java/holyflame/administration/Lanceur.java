package holyflame.administration;

import java.awt.Desktop;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Point d'entree du logiciel. En service normal il ne fait rien ; installe sur un poste, il
 * prepare tout ce qu'un serveur fournirait d'habitude.
 *
 * Une ecole qui n'a pas encore les moyens d'un hebergement doit pouvoir faire tourner le
 * logiciel sur l'ordinateur du secretariat, sans installer Java, sans installer MySQL, sans
 * ligne de commande. Le paquet embarque son propre Java ; ce lanceur se charge du reste :
 *
 *   - la base de donnees devient un fichier, dans un dossier ou l'utilisateur a le droit
 *     d'ecrire (le dossier d'installation, lui, ne l'est pas toujours) ;
 *   - les documents televerses vont a cote de cette base, pour qu'une sauvegarde soit une
 *     simple copie de dossier ;
 *   - le logiciel prend un port libre, parce qu'on ne sait pas ce qui tourne deja sur le
 *     poste, et le navigateur s'ouvre tout seul dessus.
 *
 * Rien de tout cela ne s'applique en service normal : sans le drapeau edusystem.poste, cette
 * classe passe la main sans avoir touche a un seul reglage. C'est la meme archive qui part
 * sur le serveur et dans l'installateur, et il ne doit pas y avoir deux comportements a
 * entretenir.
 */
public final class Lanceur {

    /** Drapeau pose par l'installateur. Absent, le logiciel demarre comme sur un serveur. */
    public static final String DRAPEAU_POSTE = "edusystem.poste";

    /** Ports essayes dans l'ordre. Le premier libre est retenu. */
    private static final int[] PORTS = { 8080, 8081, 8082, 8090, 8095, 8100 };

    private Lanceur() { }

    public static void main(String[] args) {
        if (Boolean.getBoolean(DRAPEAU_POSTE)) {
            try {
                preparerLePoste();
            } catch (IOException e) {
                // On continue quand meme : mieux vaut un logiciel qui demarre sur ses
                // reglages par defaut qu'un ecran noir sans explication.
                System.err.println("Preparation du poste incomplete : " + e.getMessage());
            }
        }
        AdministrationApplication.main(args);
    }

    private static void preparerLePoste() throws IOException {
        Path donnees = dossierDesDonnees();
        Files.createDirectories(donnees);
        Files.createDirectories(donnees.resolve("fichiers"));

        poserSiAbsent("spring.profiles.active", "local");
        poserSiAbsent("spring.datasource.url",
            "jdbc:h2:file:" + donnees.resolve("ecole").toAbsolutePath()
            + ";AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1");
        poserSiAbsent("app.upload.dir", donnees.resolve("fichiers").toAbsolutePath().toString());

        // Au tout premier demarrage, et a ce moment-la seulement, on choisit le mot de passe
        // du compte de direction et on l'ecrit a cote des donnees. Le laisser tirer au hasard
        // par le logiciel le ferait afficher dans une console que personne n'ouvre, et il ne
        // serait plus jamais retrouvable : la base n'en garde qu'une empreinte.
        if (!Files.exists(donnees.resolve("ecole.mv.db"))) {
            String motDePasse = motDePasseLisible();
            System.setProperty("ADMIN_PASSWORD", motDePasse);
            noterLesIdentifiants(donnees, motDePasse);
        }

        int port = premierPortLibre();
        poserSiAbsent("server.port", String.valueOf(port));

        noterLAdresse(donnees, port);
        ouvrirLeNavigateurQuandCestPret(port);
    }

    /**
     * Le dossier des donnees : sous le profil de l'utilisateur, jamais dans le dossier
     * d'installation. Un logiciel installe pour tous les utilisateurs se retrouve sous
     * Program Files, ou Windows refuse l'ecriture — et l'ecole decouvrirait le probleme le
     * jour ou elle saisit sa premiere note.
     */
    static Path dossierDesDonnees() {
        String windows = System.getenv("LOCALAPPDATA");
        if (windows != null && !windows.isBlank()) {
            return Paths.get(windows, "HolyFlame", "donnees");
        }
        return Paths.get(System.getProperty("user.home"), ".edusystem-pro", "donnees");
    }

    /**
     * Un reglage deja fourni l'emporte toujours. Celui qui lance le logiciel a la main, pour
     * reprendre une sauvegarde ou changer de port, doit pouvoir le faire sans que le lanceur
     * ecrase son choix derriere son dos.
     */
    private static void poserSiAbsent(String cle, String valeur) {
        if (System.getProperty(cle) == null) System.setProperty(cle, valeur);
    }

    /**
     * Le premier port libre de la liste. Un poste de secretariat a souvent deja quelque chose
     * sur 8080 — un autre logiciel, un reste de la veille — et le message d'erreur de Spring
     * ne veut rien dire pour la personne qui vient de double-cliquer.
     */
    static int premierPortLibre() {
        for (int port : PORTS) {
            try (ServerSocket essai = new ServerSocket()) {
                essai.setReuseAddress(false);
                essai.bind(new InetSocketAddress("0.0.0.0", port), 1);
                return port;
            } catch (IOException occupe) {
                // port pris, on passe au suivant
            }
        }
        return 0; // Spring en choisira un au hasard ; le navigateur ne s'ouvrira pas seul.
    }

    /**
     * Le navigateur s'ouvre quand le serveur repond, pas avant : une page d'erreur affichee
     * pendant que le logiciel demarre encore donne l'impression qu'il ne marche pas.
     */
    private static void ouvrirLeNavigateurQuandCestPret(int port) {
        if (port == 0) return;
        Thread guetteur = new Thread(() -> {
            String adresse = "http://localhost:" + port + "/";
            long limite = System.currentTimeMillis() + 180_000;
            while (System.currentTimeMillis() < limite) {
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress("127.0.0.1", port), 500);
                    try {
                        if (Desktop.isDesktopSupported()
                            && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                            Desktop.getDesktop().browse(URI.create(adresse));
                            return;
                        }
                    } catch (Exception sansNavigateur) {
                        // Pas de navigateur joignable : l'adresse reste affichee dans la
                        // fenetre, et dans le fichier d'identifiants.
                    }
                    System.out.println("Ouvrez votre navigateur sur " + adresse);
                    return;
                } catch (IOException pasEncore) {
                    try {
                        Thread.sleep(400);
                    } catch (InterruptedException coupe) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }, "ouverture-navigateur");
        guetteur.setDaemon(true);
        guetteur.start();
    }

    /**
     * Note l'adresse du logiciel a cote des donnees. Quelqu'un qui ferme la fenetre par
     * reflexe, ou qui revient trois semaines plus tard, doit pouvoir la retrouver.
     */
    /**
     * Un mot de passe solide mais recopiable a la main : pas de O ni de 0, pas de l ni de 1.
     * Il sera lu sur un ecran et retape sur un autre, parfois par quelqu'un qui n'a jamais
     * fait ca.
     */
    static String motDePasseLisible() {
        final String alphabet = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        java.security.SecureRandom hasard = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder(14);
        for (int i = 0; i < 14; i++) b.append(alphabet.charAt(hasard.nextInt(alphabet.length())));
        return b.toString();
    }

    /**
     * Ecrit les identifiants du premier compte, une seule fois, a cote des donnees.
     *
     * Ce fichier n'est jamais reecrit : au deuxieme demarrage le compte existe deja, le mot
     * de passe pose ici n'a plus cours, et l'ecraser ferait croire a un acces qui ne
     * fonctionne plus.
     */
    static void noterLesIdentifiants(Path donnees, String motDePasse) throws IOException {
        // Le soulignement se deduit du titre. Ecrit a la main, il garde la longueur de
        // l'ancien nom au premier changement de marque, et le fichier s'ouvre de travers
        // sous les yeux de l'ecole — c'est exactement ce qui vient d'arriver.
        String titre = "HolyFlame - premier acces";
        String texte = titre + "\r\n"
            + "=".repeat(titre.length()) + "\r\n\r\n"
            + "Adresse de connexion : admin@holyflame.com\r\n"
            + "Mot de passe         : " + motDePasse + "\r\n\r\n"
            + "Changez-le des votre premiere connexion, depuis votre fiche de compte.\r\n\r\n"
            + "Ce mot de passe n'est ecrit qu'ici. Le logiciel n'en garde qu'une empreinte :\r\n"
            + "personne ne peut le retrouver, pas meme celui qui a fait le logiciel.\r\n\r\n"
            + "Supprimez ce fichier une fois le mot de passe change.\r\n";
        ecrireLisible(donnees.resolve("PREMIER ACCES.txt"), texte);
    }

    /**
     * Ecrit un fichier texte que le Bloc-notes de Windows affichera correctement.
     *
     * Sans marque d'ordre des octets, Windows lit un fichier UTF-8 comme du texte ANSI :
     * le premier caractere accentue devient une suite de symboles, et la personne qui ouvre
     * le fichier conclut que le logiciel est casse. Les trois octets de la marque evitent ca.
     */
    private static void ecrireLisible(Path fichier, String texte) throws IOException {
        byte[] marque = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
        byte[] corps = texte.getBytes(StandardCharsets.UTF_8);
        byte[] tout = new byte[marque.length + corps.length];
        System.arraycopy(marque, 0, tout, 0, marque.length);
        System.arraycopy(corps, 0, tout, marque.length, corps.length);
        Files.write(fichier, tout);
    }

    static void noterLAdresse(Path donnees, int port) throws IOException {
        String texte = "HolyFlame tourne sur cet ordinateur.\r\n\r\n"
            + "Adresse : http://localhost:" + port + "/\r\n\r\n"
            + "Depuis un autre appareil du meme reseau (telephone, tablette), remplacez\r\n"
            + "localhost par l'adresse IP de cet ordinateur.\r\n\r\n"
            + "Vos donnees sont dans ce dossier. Pour les sauvegarder, copiez-le en entier.\r\n"
            + "Pour les restaurer, remettez cette copie a la place de ce dossier, logiciel\r\n"
            + "ferme.\r\n";
        ecrireLisible(donnees.resolve("COMMENT OUVRIR.txt"), texte);
    }
}
