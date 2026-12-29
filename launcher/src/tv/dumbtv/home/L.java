package tv.dumbtv.home;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Options › Language: the words on screen in English, French or Portuguese (Portugal). The code
 * keeps its English text, which is also the key here; {@link #t} swaps it for the chosen
 * language's, and anything without a translation (an app's name, a row the owner named) stays
 * as it is. Menus are still matched on their English items, so only what is shown is translated.
 *
 * Set by {@link Config} whenever the setting is read or changed; "auto" follows the TV's own
 * language when it is one of these, English otherwise.
 */
final class L {
    private L() {}

    private static volatile String lang = "en";
    private static final Map<String, String> FR = new HashMap<>(), PT = new HashMap<>();

    static void use(String choice) {
        String l = "auto".equals(choice) ? Locale.getDefault().getLanguage() : choice;
        lang = "fr".equals(l) || "pt".equals(l) ? l : "en";
    }

    static String lang() {
        return lang;
    }

    /** The locale dates are written in: the chosen language's, in the TV's country. */
    static Locale locale() {
        Locale tv = Locale.getDefault();
        return lang.equals(tv.getLanguage()) ? tv : new Locale(lang, "pt".equals(lang) ? "PT" : tv.getCountry());
    }

    static String t(String en) {
        if (en == null) return null;
        String s = "fr".equals(lang) ? FR.get(en) : "pt".equals(lang) ? PT.get(en) : null;
        return s != null ? s : en;
    }

    /** {@link #t} of a format string, then formatted. */
    static String f(String en, Object... args) {
        return String.format(Locale.ROOT, t(en), args);
    }

    static String[] all(List<String> en) {
        String[] out = new String[en.size()];
        for (int i = 0; i < out.length; i++) out[i] = t(en.get(i));
        return out;
    }

    static String[] all(String[] en) {
        String[] out = new String[en.length];
        for (int i = 0; i < out.length; i++) out[i] = t(en[i]);
        return out;
    }

    private static void add(String en, String fr, String pt) {
        FR.put(en, fr);
        PT.put(en, pt);
    }

    static {
        // Home, rows and menus
        add("Options", "Options", "Opções");
        add("All apps", "Toutes les apps", "Todas as apps");
        add("Apps", "Apps", "Apps");
        add("What to watch", "Que regarder", "O que ver");
        add("Inputs", "Entrées", "Entradas");
        add("Could not open that", "Impossible d'ouvrir ceci", "Não foi possível abrir");
        add("Sort: Most used", "Tri : les plus utilisées", "Ordenar: mais usadas");
        add("Sort: My order", "Tri : mon ordre", "Ordenar: a minha ordem");
        add("Sort: A–Z", "Tri : A–Z", "Ordenar: A–Z");
        add("Move", "Déplacer", "Mover");
        add("Add to row…", "Ajouter à une ligne…", "Adicionar a uma linha…");
        add("App info", "Infos sur l'app", "Informações da app");
        add("Added. It shows on the home screen.", "Ajoutée. Elle apparaît sur l'accueil.",
                "Adicionada. Aparece no ecrã inicial.");
        add("Move row", "Déplacer la ligne", "Mover a linha");
        add("Rename row…", "Renommer la ligne…", "Mudar o nome da linha…");
        add("Rename row", "Renommer la ligne", "Mudar o nome da linha");
        add("Row options…", "Options de la ligne…", "Opções da linha…");
        add("Up and down move the row. Any other key drops it.",
                "Haut et bas déplacent la ligne. Toute autre touche la pose.",
                "Cima e baixo movem a linha. Qualquer outra tecla larga-a.");
        add("+  Add apps", "+  Ajouter des apps", "+  Adicionar apps");
        add("Rename", "Renommer", "Mudar o nome");
        add("Remove from row", "Retirer de la ligne", "Retirar da linha");
        add("Hide", "Masquer", "Ocultar");
        add("App order is Recently used. Pick Your order in Options to move tiles.",
                "L'ordre des apps est « Utilisées récemment ». Choisissez « Votre ordre » dans les Options pour déplacer les tuiles.",
                "A ordem das apps é «Usadas recentemente». Escolha «A sua ordem» nas Opções para mover os mosaicos.");
        add("Hidden. Bring it back from Options.", "Masquée. Réaffichez-la depuis les Options.",
                "Ocultada. Pode repô-la nas Opções.");
        add("Save", "Enregistrer", "Guardar");
        add("Original", "Original", "Original");
        add("Cancel", "Annuler", "Cancelar");
        add("Done", "OK", "Concluído");
        add("Delete", "Supprimer", "Eliminar");
        add("Reset", "Réinitialiser", "Repor");
        add("Choose apps", "Choisir les apps", "Escolher apps");
        add("Move up", "Monter", "Subir");
        add("Move down", "Descendre", "Descer");
        add("Delete row", "Supprimer la ligne", "Eliminar a linha");
        add("New row…", "Nouvelle ligne…", "Nova linha…");
        add("New row", "Nouvelle ligne", "Nova linha");
        add("Apps in %s", "Apps dans %s", "Apps em %s");
        add("Add %s to", "Ajouter %s à", "Adicionar %s a");
        add("This is the last row; it stays.", "C'est la dernière ligne, elle reste.", "É a última linha; fica.");
        add("Delete %s?", "Supprimer %s ?", "Eliminar %s?");
        add("The row goes; its apps stay installed and in All apps.",
                "La ligne disparaît ; ses apps restent installées et dans Toutes les apps.",
                "A linha desaparece; as apps continuam instaladas e em Todas as apps.");
        add("The row goes; Options brings it back.", "La ligne disparaît ; les Options permettent de la remettre.",
                "A linha desaparece; pode repô-la nas Opções.");
        add("%s is not installed", "%s n'est pas installée", "%s não está instalada");

        // Banner, memory, inputs, sleep
        add("Open in %s", "Ouvrir dans %s", "Abrir em %s");
        add("Hold", "Maintenir", "Manter");
        add("Memory", "Mémoire", "Memória");
        add("%s MB free of %s MB", "%s Mo libres sur %s Mo", "%s MB livres de %s MB");
        add(" · running low", " · mémoire faible", " · pouca memória");
        add("Could not open input", "Impossible d'ouvrir l'entrée", "Não foi possível abrir a entrada");
        add("No signal", "Aucun signal", "Sem sinal");
        add("Still watching?", "Vous regardez toujours ?", "Ainda está a ver?");
        add("The TV goes to sleep in %d:%02d", "La TV se met en veille dans %d:%02d",
                "A TV entra em suspensão dentro de %d:%02d");
        add("Press any button to keep watching", "Appuyez sur une touche pour continuer",
                "Prima qualquer botão para continuar a ver");
        add("dumbtv home may not change the sleep timer yet. Over adb, once:",
                "dumbtv home ne peut pas encore changer la mise en veille. Par adb, une fois :",
                "O dumbtv home ainda não pode alterar a suspensão. Por adb, uma vez:");

        // Options
        add("Next wallpaper", "Fond d'écran suivant", "Imagem de fundo seguinte");
        add("Apps on home screen", "Apps sur l'accueil", "Apps no ecrã inicial");
        add("Inputs on home screen", "Entrées sur l'accueil", "Entradas no ecrã inicial");
        add("Reset order, names and hidden tiles", "Réinitialiser ordre, noms et tuiles masquées",
                "Repor ordem, nomes e mosaicos ocultos");
        add("Open the TV's own home screen", "Ouvrir l'accueil d'origine de la TV", "Abrir o ecrã inicial original da TV");
        add("Options and Settings are hidden on the home screen now. Hold ☰ Menu for %d seconds to come back here.",
                "Options et Paramètres sont maintenant masqués sur l'accueil. Maintenez ☰ Menu %d secondes pour revenir ici.",
                "As Opções e Definições estão agora ocultas no ecrã inicial. Mantenha ☰ Menu premido %d segundos para voltar aqui.");
        add("DNS filter", "Filtre DNS", "Filtro DNS");
        add("personalDNSfilter is turned off. Over adb, once: pm enable %s",
                "personalDNSfilter est désactivé. Par adb, une fois : pm enable %s",
                "O personalDNSfilter está desativado. Por adb, uma vez: pm enable %s");
        add("Starting the DNS filter…", "Démarrage du filtre DNS…", "A iniciar o filtro DNS…");
        add("On  ›", "Actif  ›", "Ativo  ›");
        add("Paused, OK to start  ›", "En pause, OK pour démarrer  ›", "Em pausa, OK para iniciar  ›");
        add("Check for updates", "Rechercher des mises à jour", "Procurar atualizações");
        add("Version %s  ›", "Version %s  ›", "Versão %s  ›");
        add("Checking…", "Vérification…", "A verificar…");
        add("Could not check, try later  ›", "Vérification impossible, réessayez plus tard  ›",
                "Não foi possível verificar, tente mais tarde  ›");
        add("Up to date (%s)  ›", "À jour (%s)  ›", "Atualizado (%s)  ›");
        add("Installing %s…", "Installation de %s…", "A instalar %s…");
        add("Show the Apps row", "Afficher la ligne Apps", "Mostrar a linha Apps");
        add("Row: %s  ·  %s", "Ligne : %s  ·  %s", "Linha: %s  ·  %s");
        add("1 app", "1 app", "1 app");
        add("%d apps", "%d apps", "%d apps");
        add("Reset the home screen layout?", "Réinitialiser l'agencement de l'accueil ?",
                "Repor a disposição do ecrã inicial?");
        add("Order, names and hidden tiles go back to default. Colors and sizes stay.",
                "L'ordre, les noms et les tuiles masquées reviennent par défaut. Les couleurs et tailles restent.",
                "A ordem, os nomes e os mosaicos ocultos voltam ao predefinido. As cores e tamanhos mantêm-se.");
        add("Settings file: %1$s\nOne wallpaper: name it exactly wallpaper.jpg (or .png) and put it in that folder"
                        + "\nSeveral wallpapers: put them in %2$s/ with any names, and pick a rotation"
                        + "\nThen pick Background › Image file or Adaptive wallpaper tint. No permission is needed"
                        + "\nOn Fire OS 8 adb cannot reach that folder; use /sdcard/Android/media/%3$s/ instead"
                        + "\nAdaptive wallpaper tint shows graphite until you add a wallpaper"
                        + "\nInternet is used only for updates and, with tmdb.key set in that file, for TMDB suggestions and What to watch (its trailers come from YouTube)."
                        + " No tracking, no ads, no accounts."
                        + "\nThis product uses the TMDB API but is not endorsed or certified by TMDB.",
                "Fichier de réglages : %1$s\nUn fond d'écran : nommez-le exactement wallpaper.jpg (ou .png) et placez-le dans ce dossier"
                        + "\nPlusieurs fonds : placez-les dans %2$s/ avec n'importe quel nom, et choisissez une rotation"
                        + "\nPuis choisissez Fond › Fichier image ou Teinte adaptative du fond. Aucune permission n'est nécessaire"
                        + "\nSur Fire OS 8, adb n'atteint pas ce dossier ; utilisez /sdcard/Android/media/%3$s/ à la place"
                        + "\nLa teinte adaptative reste graphite tant qu'aucun fond n'est ajouté"
                        + "\nInternet ne sert qu'aux mises à jour et, avec tmdb.key dans ce fichier, aux suggestions TMDB et à Que regarder (ses bandes-annonces viennent de YouTube)."
                        + " Aucun pistage, aucune pub, aucun compte."
                        + "\nCe produit utilise l'API TMDB mais n'est ni approuvé ni certifié par TMDB.",
                "Ficheiro de definições: %1$s\nUma imagem de fundo: chame-lhe exatamente wallpaper.jpg (ou .png) e coloque-a nessa pasta"
                        + "\nVárias imagens: coloque-as em %2$s/ com qualquer nome e escolha uma rotação"
                        + "\nDepois escolha Fundo › Ficheiro de imagem ou Tonalidade adaptativa do fundo. Não é preciso nenhuma permissão"
                        + "\nNo Fire OS 8 o adb não chega a essa pasta; use /sdcard/Android/media/%3$s/"
                        + "\nA tonalidade adaptativa fica grafite até adicionar uma imagem"
                        + "\nA Internet só é usada para as atualizações e, com tmdb.key nesse ficheiro, para as sugestões TMDB e O que ver (os trailers vêm do YouTube)."
                        + " Sem rastreio, sem anúncios, sem contas."
                        + "\nEste produto usa a API do TMDB mas não é aprovado nem certificado pelo TMDB.");

        // Updates
        add("dumbtv home may not install updates yet. Over adb, once:",
                "dumbtv home ne peut pas encore installer de mises à jour. Par adb, une fois :",
                "O dumbtv home ainda não pode instalar atualizações. Por adb, uma vez:");
        add("Downloading dumbtv home %s…", "Téléchargement de dumbtv home %s…", "A transferir o dumbtv home %s…");
        add("The update did not download correctly", "La mise à jour n'a pas été téléchargée correctement",
                "A atualização não foi transferida corretamente");
        add("Could not install the update", "Impossible d'installer la mise à jour", "Não foi possível instalar a atualização");
        add("Update not installed", "Mise à jour non installée", "Atualização não instalada");

        // Option titles
        add("Language", "Langue", "Idioma");
        add("Accent color", "Couleur d'accent", "Cor de destaque");
        add("Tile size", "Taille des tuiles", "Tamanho dos mosaicos");
        add("Banner", "Bandeau", "Faixa");
        add("Layout", "Disposition", "Disposição");
        add("App order", "Ordre des apps", "Ordem das apps");
        add("App names", "Noms des apps", "Nomes das apps");
        add("Clock", "Horloge", "Relógio");
        add("Memory meter", "Jauge mémoire", "Indicador de memória");
        add("Inputs row", "Ligne des entrées", "Linha de entradas");
        add("Suggestions banner", "Bandeau de suggestions", "Faixa de sugestões");
        add("Banner speed", "Vitesse du bandeau", "Velocidade da faixa");
        add("TV sleep", "Mise en veille", "Suspensão da TV");
        add("Suggestions in the banner", "Suggestions dans le bandeau", "Sugestões na faixa");
        add("Open TMDB suggestions in", "Ouvrir les suggestions TMDB dans", "Abrir sugestões TMDB em");
        add("Home button opens", "Le bouton Home ouvre", "O botão Home abre");
        add("Updates", "Mises à jour", "Atualizações");
        add("Open inputs with", "Ouvrir les entrées avec", "Abrir entradas com");
        add("Background", "Fond", "Fundo");
        add("Image dim", "Assombrissement de l'image", "Escurecimento da imagem");
        add("Wallpaper rotation", "Rotation du fond d'écran", "Rotação da imagem de fundo");
        add("Child lock", "Verrou enfant", "Bloqueio infantil");
        add("Focus ring", "Contour de sélection", "Contorno de seleção");
        add("Tile corners", "Coins des tuiles", "Cantos dos mosaicos");
        add("App tile style", "Style des tuiles", "Estilo dos mosaicos");

        // Option values
        add("Sand", "Sable", "Areia");
        add("Sage", "Sauge", "Salva");
        add("Mist", "Brume", "Névoa");
        add("White", "Blanc", "Branco");
        add("Stone", "Pierre", "Pedra");
        add("Slate", "Ardoise", "Ardósia");
        add("Graphite", "Graphite", "Grafite");
        add("Moss", "Mousse", "Musgo");
        add("Ocean", "Océan", "Oceano");
        add("Plum", "Prune", "Ameixa");
        add("Charcoal", "Charbon", "Carvão");
        add("Onyx", "Onyx", "Ónix");
        add("Navy", "Marine", "Azul-marinho");
        add("Forest", "Forêt", "Floresta");
        add("Wine", "Bordeaux", "Vinho");
        add("Extra small", "Très petite", "Muito pequeno");
        add("Small", "Petite", "Pequeno");
        add("Medium", "Moyenne", "Médio");
        add("Large", "Grande", "Grande");
        add("Extra large", "Très grande", "Muito grande");
        add("Scrolls with the rows", "Défile avec les lignes", "Desliza com as linhas");
        add("Stays, rows move under it", "Reste fixe, les lignes passent dessous", "Fica fixa, as linhas passam por baixo");
        add("Rows", "Lignes", "Linhas");
        add("Grid", "Grille", "Grelha");
        add("Your order", "Votre ordre", "A sua ordem");
        add("Recently used", "Utilisées récemment", "Usadas recentemente");
        add("On focus", "À la sélection", "Ao selecionar");
        add("Always", "Toujours", "Sempre");
        add("Never", "Jamais", "Nunca");
        add("System", "Système", "Sistema");
        add("24-hour", "24 heures", "24 horas");
        add("12-hour", "12 heures", "12 horas");
        add("Hidden", "Masqué", "Oculto");
        add("Shown", "Affiché", "Visível");
        add("Off", "Désactivé", "Desligado");
        add("On", "Activé", "Ligado");
        add("After 15 min", "Après 15 min", "Após 15 min");
        add("After 30 min", "Après 30 min", "Após 30 min");
        add("After 1 h", "Après 1 h", "Após 1 h");
        add("After 2 h", "Après 2 h", "Após 2 h");
        add("After 4 h", "Après 4 h", "Após 4 h");
        add("The service's app", "L'app du service", "A app do serviço");
        add("The TV's own home screen", "L'accueil d'origine de la TV", "O ecrã inicial original da TV");
        add("Check every day", "Vérifier chaque jour", "Verificar todos os dias");
        add("Automatic", "Automatique", "Automático");
        add("The TV's app", "L'app de la TV", "A app da TV");
        add("Black", "Noir", "Preto");
        add("Midnight", "Minuit", "Meia-noite");
        add("Image file", "Fichier image", "Ficheiro de imagem");
        add("Adaptive solid", "Uni adaptatif", "Sólido adaptativo");
        add("Adaptive wallpaper tint", "Teinte adaptative du fond", "Tonalidade adaptativa do fundo");
        add("Ambient (the banner, blurred)", "Ambiance (le bandeau, flouté)", "Ambiente (a faixa, desfocada)");
        add("Every return home", "À chaque retour à l'accueil", "A cada regresso ao início");
        add("Every hour", "Toutes les heures", "A cada hora");
        add("Every day", "Tous les jours", "Todos os dias");
        add("By time of day", "Selon l'heure", "Conforme a hora do dia");
        add("Tile colour", "Couleur de la tuile", "Cor do mosaico");
        add("Accent", "Accent", "Destaque");
        add("Square", "Carrés", "Retos");
    }
}
