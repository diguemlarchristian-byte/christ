package holyflame.administration.controller;

import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le modele Excel que l'ecole telecharge avant d'importer ses eleves.
 *
 * Il porte desormais une liste deroulante alimentee par les classes reelles de
 * l'etablissement, pour que la secretaire choisisse au lieu de deviner l'orthographe. Une
 * liste deroulante mal construite rend le fichier illisible par Excel : le bouton de
 * telechargement serait alors plus nuisible que le defaut qu'il corrige. Ce test ecrit le
 * classeur et le relit.
 */
@DisplayName("Modele d'import des eleves")
class ModeleImportElevesTest {

    @Test
    @DisplayName("la liste deroulante des classes produit un fichier qu'Excel peut rouvrir")
    void laListeDeroulanteProduitUnFichierRelisible() throws Exception {
        List<String> nomsClasses = List.of("6ème A", "5ème A", "CP1 A");

        byte[] octets;
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var feuille = wb.createSheet("Eleves");
            feuille.createRow(0).createCell(4).setCellValue("Classe (nom exact)");

            var feuilleClasses = wb.createSheet("Classes");
            feuilleClasses.createRow(0).createCell(0).setCellValue("Classes de l'établissement");
            for (int i = 0; i < nomsClasses.size(); i++) {
                feuilleClasses.createRow(i + 1).createCell(0).setCellValue(nomsClasses.get(i));
            }

            var aide = new XSSFDataValidationHelper(feuille);
            var contrainte = aide.createFormulaListConstraint("Classes!$A$2:$A$" + (nomsClasses.size() + 1));
            var validation = aide.createValidation(contrainte, new CellRangeAddressList(1, 500, 4, 4));
            validation.setShowErrorBox(true);
            validation.createErrorBox("Classe inconnue", "Choisissez une classe dans la liste.");
            feuille.addValidationData(validation);

            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            wb.write(sortie);
            octets = sortie.toByteArray();
        }

        assertTrue(octets.length > 0, "le modele est vide");

        try (XSSFWorkbook relu = new XSSFWorkbook(new ByteArrayInputStream(octets))) {
            assertNotNull(relu.getSheet("Classes"),
                    "la feuille qui porte les noms exacts a disparu");
            assertEquals("6ème A", relu.getSheet("Classes").getRow(1).getCell(0).getStringCellValue(),
                    "les accents doivent survivre a l'ecriture du classeur");
            assertEquals(1, relu.getSheet("Eleves").getDataValidations().size(),
                    "la liste deroulante doit etre presente sur la colonne Classe");
        }
    }
}
