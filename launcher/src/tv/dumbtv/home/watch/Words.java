package tv.dumbtv.home.watch;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What to watch in English, French or Portuguese (Portugal), as the home screen's own L: the
 * code keeps its English text, which is also the key here. Set once, from the language the home
 * screen opens this with; these words are only loaded in this screen's own process.
 */
final class Words {
    private static final Map<String, String> FR = new HashMap<>(), PT = new HashMap<>();
    private static String lang = "en";

    private Words() {}

    static void use(String l) {
        lang = "fr".equals(l) || "pt".equals(l) ? l : "en";
    }

    static String lang() {
        return lang;
    }

    /** The language TMDB is asked in. */
    static String tag() {
        return "fr".equals(lang) ? "fr-FR" : "pt".equals(lang) ? "pt-PT" : "en-US";
    }

    static Locale locale() {
        return Locale.forLanguageTag(tag());
    }

    static String t(String en) {
        String s = "fr".equals(lang) ? FR.get(en) : "pt".equals(lang) ? PT.get(en) : null;
        return s != null ? s : en;
    }

    /** {@link #t} of a format string, then formatted. */
    static String f(String en, Object... args) {
        return String.format(locale(), t(en), args);
    }

    private static void add(String en, String fr, String pt) {
        FR.put(en, fr);
        PT.put(en, pt);
    }

    static {
        // The bar, and what is said about a title
        add("All", "Tout", "Tudo");
        add("Films", "Films", "Filmes");
        add("Series", "Séries", "Séries");
        add("My list", "Ma liste", "A minha lista");
        add("Filters", "Filtres", "Filtros");
        add("Clear every filter", "Effacer tous les filtres", "Limpar todos os filtros");
        add("Surprise me", "Surprends-moi", "Surpreende-me");
        add("Turn the trailers' sound on", "Remettre le son des bandes-annonces", "Ligar o som dos trailers");
        add("Turn the trailers' sound off", "Couper le son des bandes-annonces", "Desligar o som dos trailers");
        add("1 season", "1 saison", "1 temporada");
        add("%d seasons", "%d saisons", "%d temporadas");
        add("A series", "Série", "Série");
        add("By %s", "De %s", "De %s");
        add("With %s", "Avec %s", "Com %s");
        add("By %1$s, with %2$s", "De %1$s, avec %2$s", "De %1$s, com %2$s");
        add(" and ", " et ", " e ");
        add("No summary for this one.", "Pas de résumé pour celui-ci.", "Sem resumo para este.");
        add("Hold: options", "Maintenir : options", "Manter: opções");
        add("More options", "Plus d'options", "Mais opções");
        add("Open in %s", "Ouvrir dans %s", "Abrir em %s");
        add("Trailer, full screen", "Bande-annonce en plein écran", "Trailer em ecrã inteiro");
        add("More like this", "D'autres dans le même esprit", "Outros do mesmo género");
        add("Add to my list", "Ajouter à ma liste", "Adicionar à minha lista");
        add("Remove from my list", "Retirer de ma liste", "Retirar da minha lista");
        add("Seen it", "Déjà vu", "Já vi");
        add("Not for me", "Pas pour moi", "Não é para mim");
        add("Stremio is not installed here", "Stremio n'est pas installé ici", "O Stremio não está instalado aqui");
        add("Look for “%1$s” in %2$s", "À chercher dans %2$s : « %1$s »", "Procurar «%1$s» em %2$s");

        // When there is nothing
        add("TMDB does not answer. Check the Wi-Fi, then pick Surprise me to try again.",
                "TMDB ne répond pas. Vérifiez le Wi-Fi, puis choisissez Surprends-moi pour réessayer.",
                "O TMDB não responde. Verifique o Wi-Fi e escolha Surpreende-me para tentar de novo.");
        add("Nothing here yet. Hold OK on a title to add it.",
                "Rien ici pour l'instant. Maintenez OK sur un titre pour l'ajouter.",
                "Ainda nada aqui. Mantenha OK num título para o adicionar.");
        add("Nothing matches all of that at once. Take a filter off.",
                "Rien ne correspond à tout ça à la fois. Enlevez un filtre et ça repart.",
                "Nada corresponde a tudo isto ao mesmo tempo. Retire um filtro.");

        // Rows
        add("For tonight", "Pour ce soir", "Para esta noite");
        add("On your apps already", "Déjà dans vos apps", "Já nas suas apps");
        add("In the spirit of %s", "Dans l'esprit de %s", "No espírito de %s");
        add("Back to the %ss", "Retour dans les années %s", "De volta aos anos %s");
        add("Just out", "Tout juste sortis", "Acabados de estrear");
        add("Films to watch", "Films à voir", "Filmes para ver");
        add("Series to watch", "Séries à voir", "Séries para ver");
        add("At random, within your filters", "Au hasard, selon vos filtres", "Ao acaso, segundo os seus filtros");
        add("Best rated", "Les mieux notés", "Os mais bem classificados");
        add("Most seen", "Les plus vus", "Os mais vistos");
        add("Newest", "Les plus récents", "Os mais recentes");
        add("Under the radar", "Passés sous les radars", "Passaram despercebidos");
        add("Under 90 minutes, and done", "Moins d'1 h 30, et c'est réglé", "Menos de 1 h 30 e está feito");
        add("Based on a true story", "D'après une histoire vraie", "Baseado numa história verídica");
        add("Heists and cons", "Braquages et arnaques", "Assaltos e burlas");
        add("Stuck in time", "Coincés dans le temps", "Presos no tempo");
        add("Whodunnit?", "Qui a fait le coup ?", "Quem foi o culpado?");
        add("Survive, whatever it takes", "Survivre, coûte que coûte", "Sobreviver, custe o que custar");
        add("Hit the road", "Prendre la route", "Fazer-se à estrada");
        add("After the end of the world", "Après la fin du monde", "Depois do fim do mundo");
        add("Far from Earth", "Loin de la Terre", "Longe da Terra");
        add("Dark laughs", "Rire jaune", "Riso amargo");
        add("Double agents", "Agents doubles", "Agentes duplos");
        add("Revenge, served cold", "La vengeance est un plat", "A vingança serve-se fria");
        add("Family business, mafia style", "Affaires de famille, version mafia", "Negócios de família, versão máfia");
        add("Nothing but the truth", "La vérité, toute la vérité", "A verdade, toda a verdade");
        add("Breaking out", "S'évader", "Em fuga");
        add("Growing up is complicated", "Grandir, c'est compliqué", "Crescer é complicado");
        add("Proper laughs", "Pour rire franchement", "Para rir a sério");
        add("Leave the lights on", "Lumière allumée", "De luz acesa");
        add("With the kids", "Avec les enfants", "Com as crianças");
        add("Done in a weekend", "Pliées en un week-end", "Despachadas num fim de semana");
        add("Series you can't put down", "Des séries qu'on ne lâche pas", "Séries que não se largam");
        add("Learn, without the boredom", "Apprendre sans s'ennuyer", "Aprender sem aborrecimento");
        add("The landmarks", "Les monuments", "Os incontornáveis");
        add("Falling in love", "Tomber amoureux", "Apaixonar-se");
        add("Animated, not only for kids", "Dessinés, pas que pour les petits", "Animação, não só para miúdos");
        add("Vampires and zombies", "Vampires et zombies", "Vampiros e zombies");
        add("At the table", "À table", "À mesa");
        add("Past their limits", "Dépasser ses limites", "Superar os limites");
        add("On a killer's trail", "Sur la piste d'un tueur", "No rasto de um assassino");
        add("Korean cinema", "Le cinéma coréen", "Cinema coreano");
        add("Japanese cinema", "Le cinéma japonais", "Cinema japonês");
        add("Italian cinema", "Le cinéma italien", "Cinema italiano");
        add("Spanish cinema", "Le cinéma espagnol", "Cinema espanhol");
        add("Nordic chill", "Le froid du Nord", "O frio do Norte");
        add("French cinema", "Le cinéma français", "Cinema francês");
        add("Belgian cinema", "Le cinéma belge", "Cinema belga");
        add("With a British accent", "L'accent britannique", "Com sotaque britânico");
        add("From Latin America", "D'Amérique latine", "Da América Latina");
        add("From Iran and Turkey", "D'Iran et de Turquie", "Do Irão e da Turquia");
        add("Hong Kong, China, Taiwan", "Hong Kong, Chine, Taïwan", "Hong Kong, China, Taiwan");
        add("German cinema", "Le cinéma allemand", "Cinema alemão");
        add("Indian cinema", "Le cinéma indien", "Cinema indiano");

        // Filters: what they are called
        add("Genres", "Genres", "Géneros");
        add("Themes", "Thèmes", "Temas");
        add("Years", "Années", "Anos");
        add("Length", "Durée", "Duração");
        add("Rating", "Note", "Classificação");
        add("Countries", "Pays", "Países");
        add("Languages", "Langues", "Línguas");
        add("Any language", "Toutes", "Todas");
        add("The language a film or series was made in. Kept until you change it; a country picked under Countries goes first.",
                "La langue de tournage du film ou de la série. Le choix est gardé ; un pays choisi dans Pays passe avant.",
                "A língua original do filme ou da série. A escolha fica guardada; um país escolhido em Países passa à frente.");
        add("Where to watch", "Où regarder", "Onde ver");
        add("Settings", "Réglages", "Definições");
        add("Clear all", "Tout effacer", "Limpar tudo");
        add("Show them", "Voir", "Ver");
        add("TMDB does not answer", "TMDB ne répond pas", "O TMDB não responde");
        add("Nothing matches", "Rien ne correspond", "Nada corresponde");
        add("1 film", "1 film", "1 filme");
        add("%,d films", "%,d films", "%,d filmes");
        add("%,d series", "%,d séries", "%,d séries");
        add("1 series", "1 série", "1 série");
        add(" or ", " ou ", " ou ");
        add("If you pick several", "Si vous en choisissez plusieurs", "Se escolher vários");
        add("All of them at once", "Tous à la fois", "Todos ao mesmo tempo");
        add("Any of them", "L'un ou l'autre", "Um ou outro");
        add("Last 5 years", "5 dernières", "Últimos 5");
        add("2010s", "Années 2010", "Anos 2010");
        add("2000s", "Années 2000", "Anos 2000");
        add("90s", "Années 90", "Anos 90");
        add("80s", "Années 80", "Anos 80");
        add("70s", "Années 70", "Anos 70");
        add("Any year", "Toutes", "Todos");
        add("Before %s", "Avant %s", "Antes de %s");
        add("Since %s", "Depuis %s", "Desde %s");
        add("To the year, with left and right", "À l'année près, avec gauche et droite", "Ano a ano, com esquerda e direita");
        add("The start", "Début", "Início");
        add("From %s", "De %s", "De %s");
        add("Today", "Aujourd'hui", "Hoje");
        add("To %s", "À %s", "A %s");
        add("%s and up", "%s et plus", "%s ou mais");
        add("Whose streaming offers?", "Les offres de quel pays ?", "Ofertas de que país?");
        add("OK on a title opens", "OK sur un titre ouvre", "OK num título abre");
        add("Your app, else Stremio", "Le service, sinon Stremio", "O serviço, senão o Stremio");
        add("Always Stremio", "Toujours Stremio", "Sempre o Stremio");
        add("Trailers, when nothing is pressed", "Les bandes-annonces, sans rien toucher", "Trailers, sem tocar em nada");
        add("Take the whole screen", "Passent en plein écran", "Passam a ecrã inteiro");
        add("Stay in their place", "Restent à leur place", "Ficam no seu lugar");
        add("None, pictures only", "Aucune, seulement des photos", "Nenhum, só imagens");
        add("Films and pictures: TMDB. Where they stream: JustWatch. Trailers: YouTube, under its terms of service (youtube.com/t/terms). "
                        + "This product uses the TMDB API but is not endorsed or certified by TMDB.",
                "Films et images : TMDB. Disponibilités : JustWatch. Bandes-annonces : YouTube, selon ses conditions d'utilisation (youtube.com/t/terms). "
                        + "Ce produit utilise l'API TMDB mais n'est ni approuvé ni certifié par TMDB.",
                "Filmes e imagens: TMDB. Disponibilidade: JustWatch. Trailers: YouTube, segundo os seus termos de serviço (youtube.com/t/terms). "
                        + "Este produto usa a API do TMDB mas não é aprovado nem certificado pelo TMDB.");

        // Filters: the languages
        add("French", "Français", "Francês");
        add("English", "Anglais", "Inglês");
        add("Spanish", "Espagnol", "Espanhol");
        add("Italian", "Italien", "Italiano");
        add("Portuguese", "Portugais", "Português");
        add("German", "Allemand", "Alemão");
        add("Dutch", "Néerlandais", "Neerlandês");
        add("Danish", "Danois", "Dinamarquês");
        add("Swedish", "Suédois", "Sueco");
        add("Norwegian", "Norvégien", "Norueguês");
        add("Polish", "Polonais", "Polaco");
        add("Russian", "Russe", "Russo");
        add("Turkish", "Turc", "Turco");
        add("Arabic", "Arabe", "Árabe");
        add("Persian", "Persan", "Persa");
        add("Korean", "Coréen", "Coreano");
        add("Japanese", "Japonais", "Japonês");
        add("Chinese", "Chinois", "Chinês");
        add("Hindi", "Hindi", "Hindi");

        // Filters: the choices
        add("Action", "Action", "Ação");
        add("Adventure", "Aventure", "Aventura");
        add("Animation", "Animation", "Animação");
        add("Comedy", "Comédie", "Comédia");
        add("Crime", "Policier", "Policial");
        add("Documentary", "Documentaire", "Documentário");
        add("Drama", "Drame", "Drama");
        add("Family", "Famille", "Família");
        add("Fantasy", "Fantastique", "Fantasia");
        add("War", "Guerre", "Guerra");
        add("History", "Histoire", "História");
        add("Horror", "Horreur", "Terror");
        add("Music", "Musique", "Música");
        add("Mystery", "Mystère", "Mistério");
        add("Romance", "Romance", "Romance");
        add("Science fiction", "Science-fiction", "Ficção científica");
        add("Thriller", "Thriller", "Thriller");
        add("Western", "Western", "Western");
        add("True story", "Histoire vraie", "História verídica");
        add("Heist", "Braquage", "Assalto");
        add("Con", "Arnaque", "Burla");
        add("Time travel", "Voyage dans le temps", "Viagem no tempo");
        add("Investigation", "Enquête", "Investigação");
        add("Serial killer", "Tueur en série", "Assassino em série");
        add("Mafia", "Mafia", "Máfia");
        add("Spies", "Espionnage", "Espionagem");
        add("Trial", "Procès", "Julgamento");
        add("Prison and escape", "Prison et évasion", "Prisão e fuga");
        add("Revenge", "Vengeance", "Vingança");
        add("Survival", "Survie", "Sobrevivência");
        add("End of the world", "Fin du monde", "Fim do mundo");
        add("Space", "Espace", "Espaço");
        add("Artificial intelligence", "Intelligence artificielle", "Inteligência artificial");
        add("Vampires", "Vampires", "Vampiros");
        add("Zombies", "Zombies", "Zombies");
        add("Haunted house", "Maison hantée", "Casa assombrada");
        add("Road trip", "Road trip", "Road trip");
        add("Island", "Île", "Ilha");
        add("Small town", "Petite ville", "Cidade pequena");
        add("Dark humour", "Humour noir", "Humor negro");
        add("Coming of age", "Devenir adulte", "Tornar-se adulto");
        add("Sport", "Sport", "Desporto");
        add("Cooking", "Cuisine", "Cozinha");
        add("Christmas", "Noël", "Natal");
        add("France", "France", "França");
        add("Belgium", "Belgique", "Bélgica");
        add("Switzerland", "Suisse", "Suíça");
        add("Luxembourg", "Luxembourg", "Luxemburgo");
        add("Portugal", "Portugal", "Portugal");
        add("Spain", "Espagne", "Espanha");
        add("Italy", "Italie", "Itália");
        add("United Kingdom", "Royaume-Uni", "Reino Unido");
        add("Ireland", "Irlande", "Irlanda");
        add("Germany", "Allemagne", "Alemanha");
        add("Denmark", "Danemark", "Dinamarca");
        add("Sweden", "Suède", "Suécia");
        add("Norway", "Norvège", "Noruega");
        add("Poland", "Pologne", "Polónia");
        add("United States", "États-Unis", "Estados Unidos");
        add("Canada", "Canada", "Canadá");
        add("Mexico", "Mexique", "México");
        add("Brazil", "Brésil", "Brasil");
        add("Argentina", "Argentine", "Argentina");
        add("South Korea", "Corée du Sud", "Coreia do Sul");
        add("Japan", "Japon", "Japão");
        add("China", "Chine", "China");
        add("Hong Kong", "Hong Kong", "Hong Kong");
        add("India", "Inde", "Índia");
        add("Iran", "Iran", "Irão");
        add("Turkey", "Turquie", "Turquia");
        add("Australia", "Australie", "Austrália");
        add("Under 1 h 30", "Moins d'1 h 30", "Menos de 1 h 30");
        add("1 h 30 to 2 h", "1 h 30 à 2 h", "1 h 30 a 2 h");
        add("Over 2 h", "Plus de 2 h", "Mais de 2 h");
        add("Short episodes", "Épisodes courts", "Episódios curtos");
        add("Long episodes", "Épisodes longs", "Episódios longos");
        add("Miniseries", "Mini-séries", "Minisséries");
    }
}
