import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Dessine l'icone du logiciel et l'ecrit au format .ico.
 *
 * Un paquet livre avec l'icone Java par defaut dit a celui qui le recoit que personne ne
 * s'est occupe de la finition. C'est la premiere chose qu'on voit, avant meme d'ouvrir.
 *
 * Le dessin reprend la pastille du site : la couleur de l'etablissement, et la toque de
 * diplome en blanc. Rien de plus : une icone se lit a 16 pixels de cote.
 */
public class Icone {

    private static final Color MARINE = new Color(0x0a, 0x2a, 0x66);
    private static final Color MARINE_CLAIR = new Color(0x14, 0x3f, 0x8f);
    private static final int[] TAILLES = { 256, 128, 64, 48, 32, 16 };

    public static void main(String[] args) throws IOException {
        List<byte[]> images = new ArrayList<>();
        for (int taille : TAILLES) images.add(enPng(dessiner(taille)));
        ecrireIco(args.length > 0 ? args[0] : "edusystem.ico", images);
        System.out.println("icone ecrite — " + TAILLES.length + " tailles");
    }

    private static BufferedImage dessiner(int c) {
        BufferedImage img = new BufferedImage(c, c, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Le fond : un carre arrondi, pas un cercle. A 16 pixels, un cercle perd ses angles
        // et ne se distingue plus des dizaines d'autres pastilles de la barre des taches.
        double rayon = c * 0.22;
        g.setPaint(new java.awt.GradientPaint(0, 0, MARINE_CLAIR, c, c, MARINE));
        g.fill(new RoundRectangle2D.Double(0, 0, c, c, rayon * 2, rayon * 2));

        // La toque : un losange vu de dessus, et la tige du gland.
        double cx = c * 0.5, cy = c * 0.47;
        double demiL = c * 0.30, demiH = c * 0.155;

        GeneralPath toque = new GeneralPath(Path2D.WIND_NON_ZERO);
        toque.moveTo(cx, cy - demiH);
        toque.lineTo(cx + demiL, cy);
        toque.lineTo(cx, cy + demiH);
        toque.lineTo(cx - demiL, cy);
        toque.closePath();
        g.setColor(Color.WHITE);
        g.fill(toque);

        // Le corps du chapeau sous la planche.
        double largeurCorps = c * 0.30, hauteurCorps = c * 0.17;
        GeneralPath corps = new GeneralPath(Path2D.WIND_NON_ZERO);
        corps.moveTo(cx - largeurCorps / 2, cy + demiH * 0.35);
        corps.lineTo(cx + largeurCorps / 2, cy + demiH * 0.35);
        corps.lineTo(cx + largeurCorps / 2, cy + demiH * 0.35 + hauteurCorps);
        corps.curveTo(cx + largeurCorps / 4, cy + demiH * 0.35 + hauteurCorps * 1.5,
                      cx - largeurCorps / 4, cy + demiH * 0.35 + hauteurCorps * 1.5,
                      cx - largeurCorps / 2, cy + demiH * 0.35 + hauteurCorps);
        corps.closePath();
        g.fill(corps);

        // Le gland, seulement quand il reste lisible.
        if (c >= 32) {
            g.setStroke(new BasicStroke((float) (c * 0.045), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawLine((int) (cx + demiL * 0.78), (int) (cy + demiH * 0.12),
                       (int) (cx + demiL * 0.78), (int) (cy + demiH * 1.5));
        }

        g.dispose();
        return img;
    }

    private static byte[] enPng(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /**
     * Le conteneur .ico : un en-tete, un repertoire, puis les images. Chaque image est un PNG
     * tel quel — Windows l'accepte depuis Vista, et cela evite d'ecrire un BMP a la main avec
     * son masque de transparence inverse.
     */
    private static void ecrireIco(String chemin, List<byte[]> images) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(chemin))) {
            ecrireCourt(out, 0);                 // reserve
            ecrireCourt(out, 1);                 // type : icone
            ecrireCourt(out, images.size());

            int decalage = 6 + 16 * images.size();
            for (int i = 0; i < images.size(); i++) {
                int taille = TAILLES[i];
                out.writeByte(taille >= 256 ? 0 : taille);  // largeur, 0 signifie 256
                out.writeByte(taille >= 256 ? 0 : taille);  // hauteur
                out.writeByte(0);                           // couleurs de la palette
                out.writeByte(0);                           // reserve
                ecrireCourt(out, 1);                        // plans
                ecrireCourt(out, 32);                       // bits par pixel
                ecrireLong(out, images.get(i).length);
                ecrireLong(out, decalage);
                decalage += images.get(i).length;
            }
            for (byte[] png : images) out.write(png);
        }
    }

    /** Le format .ico se lit en petit-boutiste, contrairement aux flux Java. */
    private static void ecrireCourt(DataOutputStream out, int v) throws IOException {
        out.writeByte(v & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
    }

    private static void ecrireLong(DataOutputStream out, int v) throws IOException {
        out.writeByte(v & 0xFF);
        out.writeByte((v >> 8) & 0xFF);
        out.writeByte((v >> 16) & 0xFF);
        out.writeByte((v >> 24) & 0xFF);
    }
}
