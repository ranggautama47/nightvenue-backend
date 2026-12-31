"""Deterministic full-message interaction and courtesy-prefix detection."""

from __future__ import annotations

from app.chat_text import normalize_for_dedup

_SALUTATIONS = frozenset({"kak", "bro", "sis"})

_PHRASES: dict[tuple[str, str], tuple[tuple[str, ...], ...]] = {
    ("GREETING", "ID"): (
        ("selamat", "pagi"),
        ("selamat", "pag"),
        ("selamat", "pagii"),
        ("slamat", "pag"),
        ("slamat", "pagi"),
        ("slmt", "pag"),
        ("slmt", "pagi"),
        ("slamat", "siang"),
        ("slmt", "siank"),
        ("slamat", "sroe"),
        ("slmt", "soree"),
        ("slamat", "malam"),
        ("slmt", "mlm"),
        ("selamat", "siang"),
        ("selamat", "sore"),
        ("selamat", "malam"),
        ("asalamualaikum",),
        ("assalamualikum",),
        ("aslmkm",),
        ("asslm",),
        ("assalamualakum",),
        ("assalam", "wr", "wb"),
        ("salom",),
        ("shallom",),
        ("syalom",),
        ("shlom",),
        ("halo",),
        ("haloo",),
        ("halow",),
        ("hallo",),
        ("helo",),
        ("helo", "min"),
        ("helo", "kak"),
        ("hai",),
        ("haii",),
        ("hii",),
        ("hai", "semua"),
        ("hai", "smua"),
        ("hai", "semuanya"),
        ("hai", "guyss"),
        ("halo", "kakak"),
        ("halo", "guys"),
        ("halo", "smuanya"),
        ("pagi",),
        ("pgii",),
        ("siang",),
        ("siank",),
        ("sore",),
        ("soree",),
        ("malam",),
        ("mlmm",),
        ("halooo",),
        ("hallooo",),
        ("hlo",),
        ("hlaw",),
        ("hallow",),
        ("haloh",),
        ("halloh",),
        ("aloo",),
        ("hay",),
        ("haiii",),
        ("haiy",),
        ("pgi",),
        ("paggi",),
        ("pgai",),
        ("siiang",),
        ("siangg",),
        ("siaang",),
        ("soreee",),
        ("sroe",),
        ("malem",),
        ("maleem",),
        ("met", "pagi"),
        ("met", "siang"),
        ("met", "sore"),
        ("met", "malem"),
        ("mat", "pagi"),
        ("selmat", "pagi"),
        ("selamt", "siang"),
        ("sealmat", "sore"),
        ("selamat", "mlam"),
        ("slmat", "pagi"),
        ("slamet", "siang"),
        ("slamet", "sore"),
        ("pagi", "smua"),
        ("siang", "semuaa"),
        ("assalamu", "alaikum"),
        ("assalamualaikom",),
        ("asalamu", "alaikum"),
        ("asslmualaikum",),
        ("aslmlkm",),
        ("samlekom",),
    ),
    ("GREETING", "EN"): (
        ("good", "morning"),
        ("gud", "morning"),
        ("good", "mrning"),
        ("good", "afternoon"),
        ("gud", "afternoon"),
        ("good", "evening"),
        ("gud", "evening"),
        ("hello",),
        ("helloo",),
        ("heloo",),
        ("hllo",),
        ("hi",),
        ("hey",),
        ("heyy",),
        ("helllo",),
        ("hellow",),
        ("hellooo",),
        ("helo", "there"),
        ("hy",),
        ("hiii",),
        ("hiiya",),
        ("heya",),
        ("heyyy",),
        ("heey",),
        ("yo", "there"),
        ("good", "morni"),
        ("good", "mornin"),
        ("goodmorning",),
        ("gd", "morning"),
        ("gm", "all"),
        ("morningg",),
        ("god", "morning"),
        ("good", "monring"),
        ("good", "aftrnoon"),
        ("goodafternoon",),
        ("gd", "afternoon"),
        ("good", "afternon"),
        ("good", "evning"),
        ("goodevening",),
        ("gd", "evening"),
        ("good", "evenin"),
        ("hello", "evryone"),
        ("hi", "all"),
        ("hy", "everyone"),
        ("helo", "all"),
        ("greetingz",),
        ("greetins",),
        ("hey", "thre"),
        ("hi", "therr"),
        ("hello", "thera"),
        ("hallo", "there"),
        ("howdyy",),
    ),
    ("FAREWELL", "ID"): (
        ("sampai", "jumpa"),
        ("sampai", "jmpa"),
        ("smpai", "jumpa"),
        ("sampe", "jumpa"),
        ("smpe", "jmpa"),
        ("sampai", "jumpaa"),
        ("sampai", "nanti"),
        ("sampai", "nnti"),
        ("sampe", "nanti"),
        ("smpai", "nnti"),
        ("selamat", "tinggal"),
        ("slamat", "tinggal"),
        ("slmt", "tinggal"),
        ("selamat", "tingal"),
        ("slamat", "tingal"),
        ("selmt", "tinggal"),
        ("dadah",),
        ("dadahh",),
        ("ddaah",),
        ("dadaah",),
        ("dadah", "yaah"),
        ("dadah", "kakak"),
        ("dadahh", "kak"),
        ("sampe", "jumpa", "lgi"),
        ("pamit", "dlu"),
        ("udhan", "dlu", "ya"),
        ("sampai", "jumpa", "semuanya"),
        ("sampe", "jumpa", "semuanya"),
        ("dadaaah",),
        ("daadah",),
        ("dadahhh",),
        ("dadh",),
        ("daah",),
        ("dah", "dulu"),
        ("udahan", "dulu"),
        ("udah", "dulu", "ya"),
        ("udh", "dlu"),
        ("sudah", "dulu", "ya"),
        ("udah", "ya", "dulu"),
        ("pamit", "dulu"),
        ("pamit", "yaa"),
        ("pamit", "undur", "diri"),
        ("sampai", "jumpa", "lagi"),
        ("sampai", "jumpa", "lg"),
        ("smp", "jumpa"),
        ("sampai", "jumppa"),
        ("sampai", "jupma"),
        ("sampai", "ketemu"),
        ("sampai", "ktemu", "lagi"),
        ("sampe", "ketemu"),
        ("smpe", "ktmu"),
        ("sampai", "nantii"),
        ("sampai", "ntar"),
        ("sampe", "ntar"),
        ("sampai", "bsok"),
        ("sampe", "besok"),
        ("sampai", "jumpa", "besok"),
        ("smpai", "bsk"),
        ("met", "tinggal"),
        ("selamat", "tnggal"),
        ("selamat", "tinggl"),
        ("selamt", "tinggal"),
        ("slmat", "tinggal"),
        ("duluan", "ya"),
        ("aku", "duluan"),
        ("cabut", "dulu"),
        ("cabut", "dlu", "ya"),
        ("sy", "pamit"),
        ("permisi", "dulu"),
    ),
    ("FAREWELL", "EN"): (
        ("see", "you"),
        ("see", "ya"),
        ("take", "care"),
        ("see", "u"),
        ("c", "u"),
        ("se", "you"),
        ("good", "night"),
        ("gud", "night"),
        ("good", "nite"),
        ("gud", "night", "kakak"),
        ("bye",),
        ("byee",),
        ("byeee",),
        ("byee", "bye"),
        ("goodbye",),
        ("good", "bye"),
        ("godbye",),
        ("gdbye",),
        ("goodbyee",),
        ("bye", "guys"),
        ("byee", "guys"),
        ("bye", "semua"),
        ("goodbye", "guys"),
        ("good", "bye", "bro"),
        ("good", "night", "kakak"),
        ("see", "you", "soon"),
        ("see", "u", "soon"),
        ("see", "ya", "soon"),
        ("se", "you", "soon"),
        ("byeeee",),
        ("byebye",),
        ("bye", "byee"),
        ("bbye",),
        ("byebyee",),
        ("bbyee",),
        ("goodby",),
        ("goodbey",),
        ("gudbye",),
        ("gud", "bye"),
        ("goodbyeee",),
        ("gooodbye",),
        ("see", "yaa"),
        ("see", "yu"),
        ("see", "yoo"),
        ("cya",),
        ("cyaa",),
        ("c", "ya"),
        ("see", "u", "later"),
        ("see", "you", "latr"),
        ("see", "u", "ltr"),
        ("cu", "later"),
        ("later", "alligator"),
        ("see", "you", "tmrw"),
        ("see", "u", "tmr"),
        ("see", "yu", "soon"),
        ("take", "caree"),
        ("tke", "care"),
        ("tc", "all"),
        ("gnite",),
        ("g", "nite"),
        ("good", "nigth"),
        ("good", "nihgt"),
        ("goodnite",),
        ("gd", "night"),
        ("nitey", "nite"),
        ("bye", "for", "noww"),
    ),
    ("THANKS", "ID"): (
        ("makasih",),
        ("makasih", "banyak"),
        ("makasih", "kak"),
        ("makasih", "bro"),
        ("oke", "makasih"),
        ("terima", "kasih", "kak"),
        ("mksh",),
        ("mksih",),
        ("makasi",),
        ("makasihh",),
        ("mkasi",),
        ("makasii",),
        ("makasih", "ya"),
        ("mksh", "ya"),
        ("makasi", "yaa"),
        ("makasih", "byk"),
        ("mksh", "bnyk"),
        ("makasih", "bgt"),
        ("mksh", "bngt"),
        ("terima", "kasih"),
        ("trimakasih",),
        ("trmks",),
        ("trmksh",),
        ("terimaksih",),
        ("trma", "kasih"),
        ("trimakasih", "bnyk"),
        ("makasi", "infony"),
        ("mksh", "bntuannya"),
        ("mksh", "bro"),
        ("makasi", "so", "mch"),
        ("oke", "mksh"),
        ("makasihhh",),
        ("makasiii",),
        ("maksih",),
        ("makaish",),
        ("maaksih",),
        ("mkasih",),
        ("mksi",),
        ("mksii",),
        ("makacih",),
        ("maacih",),
        ("makaciw",),
        ("makaseh",),
        ("mangkasih",),
        ("maacii",),
        ("tengkyu",),
        ("tengkiu",),
        ("makasih", "yaaa"),
        ("mksih", "yaa"),
        ("makasih", "bnyk"),
        ("makasih", "bangt"),
        ("trims",),
        ("trimss",),
        ("trimz",),
        ("trimakasi",),
        ("trimakacih",),
        ("trimksh",),
        ("trma", "ksh"),
        ("trima", "kasi"),
        ("terimakasih",),
        ("terimakasi",),
        ("terima", "ksih"),
        ("terima", "kasi"),
        ("trimakasih", "yaa"),
        ("terimakasih", "bnyk"),
        ("trmksh", "bngt"),
        ("makasih", "infonya"),
        ("mksh", "infonya"),
        ("makasih", "bantuannya"),
        ("mksih", "bntuan"),
        ("ok", "makasi"),
        ("oke", "trimakasih"),
        ("siap", "mksh"),
        ("sip", "makasih"),
    ),
    ("THANKS", "EN"): (
        ("thanks",),
        ("thanks", "a", "lot"),
        ("thanks", "for", "the", "help"),
        ("thanks", "kak"),
        ("thanks", "bro"),
        ("thank", "you", "so", "much"),
        ("thank", "you"),
        ("thankyou",),
        ("thanku",),
        ("thnks",),
        ("thks",),
        ("thx",),
        ("tank", "you"),
        ("tq",),
        ("ty",),
        ("tysm",),
        ("tyvm",),
        ("thx", "a", "lot"),
        ("thanks", "alott"),
        ("apreciate", "it"),
        ("appreciat", "it"),
        ("thks", "kak"),
        ("thank", "u"),
        ("thankss",),
        ("thanx",),
        ("thanxx",),
        ("thnx",),
        ("thnk", "you"),
        ("thnk", "u"),
        ("thankyouu",),
        ("thank", "yu"),
        ("thank", "yuo"),
        ("thnaks",),
        ("thaks",),
        ("thansk",),
        ("thenks",),
        ("tengs",),
        ("tyy",),
        ("tyty",),
        ("thx", "u"),
        ("thx", "so", "much"),
        ("thanks", "a", "lott"),
        ("thanks", "so", "mcuh"),
        ("thank", "you", "sm"),
        ("thanks", "sm"),
        ("thank", "u", "so", "much"),
        ("tysmm",),
        ("thnx", "a", "lot"),
        ("many", "thanx"),
        ("much", "apreciated"),
        ("much", "appreciatd"),
        ("appriciate", "it"),
        ("appreciate", "itt"),
        ("ok", "thx"),
        ("okay", "thnks"),
        ("thanks", "for", "info"),
        ("thx", "for", "the", "info"),
        ("thank", "you", "verry", "much"),
    ),
}

# Explicit allowlist of permitted 2-phrase combinations (replaces generic Cartesian pairing).
_ALLOWED_COMBINATIONS: dict[tuple[str, str], frozenset[tuple[str, ...]]] = {
    ("GREETING", "ID"): frozenset(
        {
            ("halo", "pagi"),
            ("hai", "selamat", "malam"),
            ("halo", "selamat", "pagi"),
        }
    ),
    ("GREETING", "EN"): frozenset(
        {
            ("hello", "good", "morning"),
            ("hi", "good", "evening"),
        }
    ),
    ("FAREWELL", "ID"): frozenset(
        {
            ("dadah", "sampai", "nanti"),
        }
    ),
    ("FAREWELL", "EN"): frozenset(
        {
            ("bye", "see", "you"),
            ("bye", "bye"),
        }
    ),
}

_PREFIX_DELIMITERS = frozenset({",", ".", "!", "?", "\n"})


def _match_phrases(
    tokens: tuple[str, ...],
    phrases: tuple[tuple[str, ...], ...],
    allowed_combinations: frozenset[tuple[str, ...]] = frozenset(),
) -> bool:
    """Return True if tokens match 1 exact phrase or an explicitly allowlisted combination."""
    if not tokens:
        return False
    return tokens in phrases or tokens in allowed_combinations


def detect_interaction(message: str) -> dict[str, str | None] | None:
    """Detect a full-message greeting, farewell, or THANKS interaction.

    Greeting and farewell retain the existing one/two-phrase and optional
    salutation rules. THANKS accepts only its exact initial inventory.
    """
    normalized = normalize_for_dedup(message)
    if not normalized:
        return None
    tokens = tuple(normalized.split())

    for language in ("ID", "EN"):
        if tokens in _PHRASES[("THANKS", language)]:
            return {"kind": "THANKS", "language": language, "salutation": None}

    candidates: list[tuple[tuple[str, ...], str | None]] = [(tokens, None)]
    if len(tokens) >= 2 and tokens[0] in _SALUTATIONS:
        candidates.append((tokens[1:], tokens[0]))
    if len(tokens) >= 2 and tokens[-1] in _SALUTATIONS:
        candidates.append((tokens[:-1], tokens[-1]))

    for core, salutation in candidates:
        for (kind, language) in (
            ("GREETING", "ID"),
            ("GREETING", "EN"),
            ("FAREWELL", "ID"),
            ("FAREWELL", "EN"),
        ):
            if _match_phrases(
                core, _PHRASES[(kind, language)], _ALLOWED_COMBINATIONS[(kind, language)]
            ):
                return {"kind": kind, "language": language, "salutation": salutation}
    return None


def detect_courtesy_prefix(message: str) -> str | None:
    """Detect an explicitly delimited greeting/THANKS prefix.

    Whitespace alone never separates courtesy from the rest of a message.
    This function only returns metadata; callers must classify the original
    full message and must not use this value to choose a business route.
    """
    delimiter_index = next(
        (index for index, char in enumerate(message) if char in _PREFIX_DELIMITERS),
        None,
    )
    if delimiter_index is None:
        return None

    prefix_text = message[:delimiter_index].strip()
    remainder = message[delimiter_index + 1 :].strip()
    if not prefix_text or not remainder:
        return None

    normalized = normalize_for_dedup(prefix_text)
    if not normalized:
        return None
    tokens = tuple(normalized.split())

    for language in ("ID", "EN"):
        if tokens in _PHRASES[("THANKS", language)]:
            return f"THANKS_{language}"

    candidates: list[tuple[tuple[str, ...], str | None]] = [(tokens, None)]
    if len(tokens) >= 2 and tokens[0] in _SALUTATIONS:
        candidates.append((tokens[1:], tokens[0]))
    if len(tokens) >= 2 and tokens[-1] in _SALUTATIONS:
        candidates.append((tokens[:-1], tokens[-1]))

    for core, _salutation in candidates:
        for kind, language in (
            ("GREETING", "ID"),
            ("GREETING", "EN"),
        ):
            if _match_phrases(
                core, _PHRASES[(kind, language)], _ALLOWED_COMBINATIONS[(kind, language)]
            ):
                return f"{kind}_{language}"
    return None
