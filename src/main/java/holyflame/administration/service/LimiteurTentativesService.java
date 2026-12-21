package holyflame.administration.service;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compte les essais rates sur une operation sensible et la ferme quelques minutes
 * quand ils s'accumulent.
 *
 * Spring Security ne limite que le formulaire de connexion, via
 * {@code CustomAuthenticationFailureHandler}. Tout le reste — un code d'acces a saisir,
 * un code de verification a confirmer — pouvait etre essaye sans fin par un compte deja
 * connecte. Un secret de 8 caracteres resiste tres bien a quelqu'un qui le tape a la main,
 * et tres mal a un automate qui dispose de la nuit.
 *
 * Les memes seuils que la connexion, volontairement : 5 essais puis 15 minutes. Une ecole
 * n'a pas a retenir deux regles differentes selon l'ecran ou elle se trouve.
 *
 * <p>Les essais rates s'oublient apres le meme delai. Sans cela, un parent qui se trompe
 * quatre fois en novembre serait verrouille des son premier essai de mars : les compteurs
 * mesureraient une maladresse etalee sur des mois comme une attaque.
 *
 * <p>Le compte est tenu en memoire, pas en base. C'est suffisant ici et c'est assume :
 * un redemarrage du serveur remet les compteurs a zero, et deux instances derriere un
 * repartiteur de charge compteraient chacune de leur cote. Le jour ou HolyFlame tourne
 * sur plusieurs instances, ce compte devra passer en base ou dans un cache partage.
 */
@Service
public class LimiteurTentativesService {

    static final int MAX_TENTATIVES = 5;
    static final long FENETRE_MINUTES = 15;

    /**
     * Les essais rates pour une cle.
     *
     * {@code verrouilleJusqua} vaut null tant que le seuil n'est pas atteint ; dans ce cas
     * c'est {@code dernierEchec} qui fait vieillir le compteur.
     */
    private record Compteur(int echecs, LocalDateTime dernierEchec, LocalDateTime verrouilleJusqua) {

        /** Vrai quand ce compteur ne dit plus rien d'utile et peut etre oublie. */
        boolean perime(LocalDateTime maintenant) {
            LocalDateTime finDeVie = verrouilleJusqua != null
                    ? verrouilleJusqua
                    : dernierEchec.plusMinutes(FENETRE_MINUTES);
            return !finDeVie.isAfter(maintenant);
        }
    }

    private final Map<String, Compteur> compteurs = new ConcurrentHashMap<>();
    private final Clock horloge;

    public LimiteurTentativesService() {
        this(Clock.systemDefaultZone());
    }

    /**
     * Horloge explicite, pour les tests.
     *
     * Deliberement le temps reel et non {@code HorlogeService}, qui documente lui-meme etre
     * « sans objet pour les delais de securite (expiration de jeton, verrouillage de compte),
     * qui doivent rester bases sur le temps ecoule reel, pas sur un fuseau local ». Un verrou
     * de quinze minutes doit durer quinze minutes meme si l'ecole change de fuseau horaire.
     */
    LimiteurTentativesService(Clock horloge) {
        this.horloge = horloge;
    }

    /**
     * Minutes restantes avant de pouvoir reessayer, ou 0 si l'operation est permise.
     *
     * Jamais 0 quand c'est verrouille : une attente de 30 secondes doit s'annoncer
     * « 1 minute » et non « 0 minute », qui se lirait comme « vous pouvez reessayer ».
     */
    public long minutesAvantReessai(String cle) {
        Compteur c = compteurs.get(cle);
        if (c == null || c.verrouilleJusqua() == null) return 0;

        LocalDateTime maintenant = LocalDateTime.now(horloge);
        if (!c.verrouilleJusqua().isAfter(maintenant)) {
            compteurs.remove(cle, c);
            return 0;
        }
        long secondes = Duration.between(maintenant, c.verrouilleJusqua()).toSeconds();
        return Math.max(1, (secondes + 59) / 60);
    }

    /** Vrai tant que l'operation reste fermee pour cette cle. */
    public boolean estVerrouille(String cle) {
        return minutesAvantReessai(cle) > 0;
    }

    /**
     * Enregistre un essai rate. Au cinquieme d'affilee, ferme l'operation pour quinze minutes.
     *
     * Le compteur est remis a zero en meme temps que le verrou est pose : a la reouverture,
     * la personne repart avec cinq essais entiers plutot que d'etre refermee au premier
     * faux pas. C'est le comportement du blocage de connexion, et il est voulu — la
     * personne qui se trompe reellement ne doit pas etre punie deux fois.
     */
    public void enregistrerEchec(String cle) {
        LocalDateTime maintenant = LocalDateTime.now(horloge);
        compteurs.compute(cle, (ignore, actuel) -> {
            // Deja verrouille : les essais pendant le verrou ne rallongent pas la peine.
            if (actuel != null && actuel.verrouilleJusqua() != null
                    && actuel.verrouilleJusqua().isAfter(maintenant)) {
                return actuel;
            }
            // Un compteur perime repart de zero : c'est ce qui fait oublier les maladresses.
            int precedents = (actuel == null || actuel.perime(maintenant)) ? 0 : actuel.echecs();
            int echecs = precedents + 1;
            return echecs >= MAX_TENTATIVES
                    ? new Compteur(0, maintenant, maintenant.plusMinutes(FENETRE_MINUTES))
                    : new Compteur(echecs, maintenant, null);
        });
        purgerLesPerimes(maintenant);
    }

    /** Efface le compte apres une reussite : les essais rates d'hier ne suivent personne. */
    public void reinitialiser(String cle) {
        compteurs.remove(cle);
    }

    /**
     * Oublie les cles qui n'ont plus rien a dire — verrou tombe, ou dernier echec trop
     * ancien. Sans ce menage, la table ne redescendrait qu'au redemarrage.
     */
    private void purgerLesPerimes(LocalDateTime maintenant) {
        compteurs.values().removeIf(c -> c.perime(maintenant));
    }
}
