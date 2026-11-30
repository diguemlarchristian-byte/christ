using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Threading;
using System.Windows.Forms;

/// <summary>
/// Installateur d'EduSystem Pro.
///
/// Le logiciel et son moteur Java sont colles a la fin de ce programme, apres le code. On les
/// retrouve par une signature ecrite dans les seize derniers octets du fichier. Windows ignore
/// ce qui suit un programme : le fichier reste un executable valide.
///
/// Tout se pose sous le profil de l'utilisateur, jamais sous Program Files. Une ecole n'a pas
/// toujours le mot de passe administrateur de son propre ordinateur, et ce logiciel doit
/// pouvoir s'installer sans appeler personne.
/// </summary>
internal static class Installateur
{
    private const string NOM = "EduSystem Pro";
    private static readonly byte[] SIGNATURE = { 0x45, 0x44, 0x55, 0x53, 0x59, 0x53, 0x30, 0x31 }; // EDUSYS01

    private static Form fenetre;
    private static Label message;
    private static ProgressBar jauge;

    [STAThread]
    private static void Main()
    {
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        ConstruireLaFenetre();
        new Thread(Installer) { IsBackground = true }.Start();
        Application.Run(fenetre);
    }

    private static void ConstruireLaFenetre()
    {
        fenetre = new Form
        {
            Text = NOM + " — installation",
            Width = 520,
            Height = 210,
            FormBorderStyle = FormBorderStyle.FixedDialog,
            StartPosition = FormStartPosition.CenterScreen,
            MaximizeBox = false,
            MinimizeBox = false,
            ControlBox = false,
            BackColor = Color.White
        };

        var titre = new Label
        {
            Text = NOM,
            Font = new Font("Segoe UI Semibold", 15F, FontStyle.Bold),
            ForeColor = Color.FromArgb(0x0a, 0x2a, 0x66),
            Location = new Point(28, 26),
            AutoSize = true
        };

        message = new Label
        {
            Text = "Preparation...",
            Font = new Font("Segoe UI", 9.5F),
            ForeColor = Color.FromArgb(0x44, 0x48, 0x50),
            Location = new Point(30, 66),
            Width = 450,
            Height = 36
        };

        jauge = new ProgressBar
        {
            Location = new Point(30, 112),
            Width = 452,
            Height = 16,
            Style = ProgressBarStyle.Continuous,
            Maximum = 1000
        };

        fenetre.Controls.Add(titre);
        fenetre.Controls.Add(message);
        fenetre.Controls.Add(jauge);
    }

    private static void Dire(string texte, int avancement)
    {
        if (fenetre == null || !fenetre.IsHandleCreated) return;
        fenetre.BeginInvoke((Action)(() =>
        {
            message.Text = texte;
            if (avancement >= 0) jauge.Value = Math.Min(1000, avancement);
        }));
    }

    private static void Installer()
    {
        try
        {
            string programme = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "Programs", NOM);

            ArreterLaVersionEnMarche();

            Dire("Installation des fichiers. Cela prend une a deux minutes.", 0);
            if (Directory.Exists(programme)) SupprimerEnEntier(programme);
            Directory.CreateDirectory(programme);
            Deposer(programme);

            string lanceur = Path.Combine(programme, NOM + ".exe");
            if (!File.Exists(lanceur))
                throw new Exception("Les fichiers du logiciel sont incomplets.");

            Dire("Creation des raccourcis...", 980);
            PoserRaccourci(Environment.GetFolderPath(Environment.SpecialFolder.Desktop), lanceur, programme);
            PoserRaccourci(Environment.GetFolderPath(Environment.SpecialFolder.Programs), lanceur, programme);

            Dire("Demarrage du logiciel...", 1000);
            Process.Start(new ProcessStartInfo(lanceur) { WorkingDirectory = programme });

            fenetre.BeginInvoke((Action)(() =>
            {
                MessageBox.Show(fenetre,
                    NOM + " est installe.\n\n"
                    + "Un raccourci a ete place sur le Bureau et dans le menu Demarrer.\n\n"
                    + "Le logiciel s'ouvre dans votre navigateur. Une fenetre noire reste\n"
                    + "ouverte pendant qu'il tourne : la fermer arrete le logiciel.",
                    NOM, MessageBoxButtons.OK, MessageBoxIcon.Information);
                fenetre.Close();
            }));
        }
        catch (Exception e)
        {
            string texte = e.Message;
            fenetre.BeginInvoke((Action)(() =>
            {
                MessageBox.Show(fenetre,
                    "L'installation n'a pas abouti.\n\n" + texte,
                    NOM, MessageBoxButtons.OK, MessageBoxIcon.Error);
                fenetre.Close();
            }));
        }
    }

    /// <summary>
    /// Une version deja en marche tiendrait ses fichiers ouverts, et le remplacement
    /// echouerait au milieu — en laissant une installation a moitie ecrasee.
    /// </summary>
    private static void ArreterLaVersionEnMarche()
    {
        Process[] enMarche = Process.GetProcessesByName(NOM);
        if (enMarche.Length == 0) return;
        Dire("Fermeture de la version en cours...", 0);
        foreach (Process p in enMarche)
        {
            try { p.Kill(); p.WaitForExit(10000); } catch { }
        }
        Thread.Sleep(2000);
    }

    /// <summary>
    /// Sort l'archive collee a la fin de ce programme et l'etale dans le dossier
    /// d'installation, sans la recopier au passage sur le disque.
    /// </summary>
    private static void Deposer(string destination)
    {
        string moi = Application.ExecutablePath;
        using (var fichier = new FileStream(moi, FileMode.Open, FileAccess.Read, FileShare.Read))
        {
            fichier.Seek(-16, SeekOrigin.End);
            var pied = new byte[16];
            if (fichier.Read(pied, 0, 16) != 16)
                throw new Exception("Ce fichier d'installation est incomplet.");

            for (int i = 0; i < 8; i++)
                if (pied[8 + i] != SIGNATURE[i])
                    throw new Exception(
                        "Ce fichier d'installation est abime. Telechargez-le a nouveau.");

            long longueur = BitConverter.ToInt64(pied, 0);
            long debut = fichier.Length - 16 - longueur;
            if (debut < 0 || longueur <= 0)
                throw new Exception("Ce fichier d'installation est abime.");

            using (var zone = new Tranche(fichier, debut, longueur))
            using (var archive = new ZipArchive(zone, ZipArchiveMode.Read))
            {
                int total = archive.Entries.Count, fait = 0;
                foreach (ZipArchiveEntry entree in archive.Entries)
                {
                    string cible = Path.Combine(destination, entree.FullName);
                    string dossier = Path.GetDirectoryName(cible);
                    if (!string.IsNullOrEmpty(dossier)) Directory.CreateDirectory(dossier);

                    // Une entree de dossier n'a pas de nom de fichier.
                    if (!string.IsNullOrEmpty(entree.Name))
                        entree.ExtractToFile(cible, true);

                    fait++;
                    if (fait % 8 == 0 || fait == total)
                        Dire("Installation des fichiers... " + fait + " sur " + total,
                             (int)(950L * fait / total));
                }
            }
        }
    }

    private static void PoserRaccourci(string dossier, string cible, string depuis)
    {
        try
        {
            Type type = Type.GetTypeFromProgID("WScript.Shell");
            object shell = Activator.CreateInstance(type);
            object lien = type.InvokeMember("CreateShortcut",
                System.Reflection.BindingFlags.InvokeMethod, null, shell,
                new object[] { Path.Combine(dossier, NOM + ".lnk") });

            Type tl = lien.GetType();
            const System.Reflection.BindingFlags poser = System.Reflection.BindingFlags.SetProperty;
            tl.InvokeMember("TargetPath", poser, null, lien, new object[] { cible });
            tl.InvokeMember("WorkingDirectory", poser, null, lien, new object[] { depuis });
            tl.InvokeMember("IconLocation", poser, null, lien, new object[] { cible });
            tl.InvokeMember("Description", poser, null, lien,
                new object[] { "Administration scolaire, sans connexion Internet" });
            tl.InvokeMember("Save", System.Reflection.BindingFlags.InvokeMethod, null, lien, null);
        }
        catch
        {
            // Un raccourci manquant n'empeche pas le logiciel de fonctionner : on n'arrete
            // pas une installation reussie pour ca.
        }
    }

    private static void SupprimerEnEntier(string dossier)
    {
        try { Directory.Delete(dossier, true); }
        catch (IOException) { Thread.Sleep(1500); Directory.Delete(dossier, true); }
    }
}

/// <summary>
/// Une fenetre de lecture sur une portion d'un fichier, vue comme un flux a part entiere.
///
/// ZipArchive a besoin de se deplacer librement dans l'archive. Plutot que de recopier 180 Mo
/// sur le disque pour les relire aussitot, on lui presente directement la tranche du fichier
/// d'installation ou se trouve l'archive.
/// </summary>
internal sealed class Tranche : Stream
{
    private readonly Stream source;
    private readonly long debut;
    private readonly long longueur;
    private long position;

    public Tranche(Stream source, long debut, long longueur)
    {
        this.source = source;
        this.debut = debut;
        this.longueur = longueur;
        this.position = 0;
    }

    public override bool CanRead { get { return true; } }
    public override bool CanSeek { get { return true; } }
    public override bool CanWrite { get { return false; } }
    public override long Length { get { return longueur; } }

    public override long Position
    {
        get { return position; }
        set { position = Math.Max(0, Math.Min(longueur, value)); }
    }

    public override int Read(byte[] tampon, int decalage, int combien)
    {
        if (position >= longueur) return 0;
        int lisible = (int)Math.Min(combien, longueur - position);
        source.Seek(debut + position, SeekOrigin.Begin);
        int lu = source.Read(tampon, decalage, lisible);
        position += lu;
        return lu;
    }

    public override long Seek(long decalage, SeekOrigin origine)
    {
        long vise;
        if (origine == SeekOrigin.Begin) vise = decalage;
        else if (origine == SeekOrigin.Current) vise = position + decalage;
        else vise = longueur + decalage;
        Position = vise;
        return position;
    }

    public override void Flush() { }
    public override void SetLength(long valeur) { throw new NotSupportedException(); }
    public override void Write(byte[] tampon, int decalage, int combien) { throw new NotSupportedException(); }
}
