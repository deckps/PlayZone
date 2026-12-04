var games = [];
var currentCategory = "PS4";
var connected = false;
var connecting = false;
var remoteBusy = false;
var pendingDownload = null;
var downloadHistory = [];
var catalogError = "";
var polling = {};
var samples = {};

function el(id) {
    return document.getElementById(id);
}

function setText(id, value) {
    if (el(id)) el(id).textContent = value;
}

function showPage(page) {
    closeGame();

    document.querySelectorAll(".page").forEach(function(item) {
        item.classList.remove("visible");
    });

    document.querySelectorAll("nav button").forEach(function(item) {
        item.classList.remove("active");
    });

    el(page).classList.add("visible");
    if (el("nav-" + page)) el("nav-" + page).classList.add("active");

    window.scrollTo(0, 0);
    updateCatalogTop();

    if (page === "catalog") { renderGames(); refreshOnlineCatalog(); }
    if (page === "transfers") renderHistory();
}

function normalizeText(value) {
    return String(value || "")
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .toLowerCase();
}

function loadCatalog() {
    try {
        var data = JSON.parse(PlayZone.getGames());
        games = Array.isArray(data) ? data : [];
    } catch (error) {
        games = [];
        catalogError = "Erro ao carregar catálogo.";
    }

    renderCategories();
    renderGames();
}

function platformCategory(game) {
 var c=normalizeText(String(game.category||"")+" "+String(game.type||""));
 if(c.includes("emulador")||c.includes("emulator"))return "Emuladores";
 if(c.includes("homebrew"))return "Homebrews";
 if(c.includes("aplicativo")||c.includes("application"))return "Aplicativos";
 return /ps2|playstation 2/i.test(String(game.platform||game.category||""))?"PS2":"PS4";
}
function renderCategories() {
 var root=el("categories");root.innerHTML="";
 [["🎮","PS4"],["🎮","PS2"],["⚒","Homebrews"],["▣","Emuladores"]].forEach(function(pair){
 var button=document.createElement("button"),icon=document.createElement("span");icon.textContent=pair[0];button.appendChild(icon);button.appendChild(document.createTextNode(pair[1]));
 button.className=pair[1]===currentCategory?"selected":"";
 button.onclick=function(){currentCategory=pair[1];renderCategories();renderGames();};root.appendChild(button);
 });
 var heading=el("catalogHeading");if(heading)heading.textContent=currentCategory==="PS4"||currentCategory==="PS2"?"Jogos de "+currentCategory:currentCategory;
 el("gameSearch").placeholder="Pesquisar "+(currentCategory==="PS4"||currentCategory==="PS2"?"jogos de "+currentCategory:currentCategory.toLowerCase())+"...";
}
var catalogItems=[], catalogLoaded=0, catalogObserver=null;
function renderGames() {
    var grid = el("gameGrid");
    var search = normalizeText(el("gameSearch").value);

    grid.innerHTML = "";

    var filtered = games.filter(function(game) {
        return normalizeText([game.name || game.title, game.cusa, ...["base","updates","dlcs"].flatMap(k => (Array.isArray(game[k]) ? game[k] : []).map(p => p.cusa))].filter(Boolean).join(" "))
            .indexOf(search) !== -1 &&
            (currentCategory === "Todos" ||
            platformCategory(game) === currentCategory);
    });

    setText("emptyCatalog", filtered.length
        ? "" : catalogError || "Nenhum jogo encontrado.");

    catalogItems=filtered; catalogLoaded=0;
    if(catalogObserver)catalogObserver.disconnect();
    appendCatalogBatch();
    var sentinel=el("catalogSentinel");
    if(!sentinel){
      sentinel=document.createElement("button");sentinel.id="catalogSentinel";sentinel.textContent="Carregar mais jogos";sentinel.style.cssText="display:block;margin:18px auto 95px;background:#20152e;color:white;border:1px solid #a16aff;border-radius:12px;padding:12px";grid.after(sentinel);
      sentinel.onclick=appendCatalogBatch;
    }
    sentinel.hidden=catalogLoaded>=catalogItems.length;
    sentinel.style.display=sentinel.hidden?"none":"block";
    if("IntersectionObserver" in window){catalogObserver=new IntersectionObserver(function(entries){if(entries.some(e=>e.isIntersecting)&&el("catalog").classList.contains("visible")&&!el("gameDetails").classList.contains("visible"))appendCatalogBatch();},{rootMargin:"250px"});catalogObserver.observe(sentinel);}
    if(!el("catalogTop")){var top=document.createElement("button");top.id="catalogTop";top.textContent="↑";top.setAttribute("aria-label","Voltar ao topo");top.style.cssText="position:fixed;right:16px;bottom:96px;z-index:30;background:#382052;color:white;border:1px solid #a16aff;border-radius:50%;width:44px;height:44px;font-size:24px;display:none";document.body.appendChild(top);top.onclick=function(){window.scrollTo({top:0,behavior:"smooth"});};window.addEventListener("scroll",updateCatalogTop,{passive:true});}
    updateCatalogTop();
}
function updateCatalogTop(){var t=el("catalogTop");if(t)t.style.display=el("catalog").classList.contains("visible")&&!el("gameDetails").classList.contains("visible")&&window.scrollY>500?"block":"none";}
function appendCatalogBatch(){
    var grid=el("gameGrid");
    catalogItems.slice(catalogLoaded,catalogLoaded+30).forEach(function(game) {
        var card = document.createElement("button");
        card.className = "game-card";

        var box = document.createElement("div");
        box.className = "cover-box";

        if (game.cover) {
            var img = document.createElement("img");
            img.loading = "lazy";
            img.decoding = "async";
            img.src = game.cover;
            img.alt = game.name || game.title;

            img.onerror = function() {
                box.textContent = "Sem capa";
            };

            box.appendChild(img);
        } else {
            box.textContent = game.name || game.title;
        }

        var name = document.createElement("div");
        name.className = "game-name";
        name.textContent = game.name || game.title;

        card.appendChild(box);
        card.appendChild(name);

        card.onclick = function() {
            openGame(game);
        };

        grid.appendChild(card);
    });
    catalogLoaded=Math.min(catalogLoaded+30,catalogItems.length);
    var sentinel=el('catalogSentinel');if(sentinel){sentinel.hidden=catalogLoaded>=catalogItems.length;sentinel.style.display=sentinel.hidden?'none':'block';}
    var count=el('catalogCount');if(count)count.textContent=catalogItems.length+' jogos';
}

function openGame(game) {
    var cover = el("detailCover");

    cover.style.display = game.cover ? "block" : "none";

    if (game.cover) cover.src = game.cover;

    cover.onerror = function() {
        cover.style.display = "none";
    };

    var background = game.background || game.cover || "";

    el("detailBackground").style.backgroundImage = background
        ? "linear-gradient(to bottom,transparent,#080809),url(" +
          JSON.stringify(background) + ")"
        : "none";

    setText("detailName", game.name || game.title);

    setText("detailCategory",
        (game.platform || "PS4") + " • " +
        (game.category || ""));

    var lang = v => v === true ? "Sim" : v === false ? "Não" : "Não informado";
    setText("detailLanguage", "Região: " + (game.region || "Não informado") + "\nDublagem PT-BR: " + lang(game.dubPtBr) + "\nLegendas PT-BR: " + lang(game.subPtBr));
    document.getElementById("detailLanguage").style.whiteSpace = "pre-line";

    var base = Array.isArray(game.base) ? game.base : [];
    var cusa = game.cusa || (base[0] && base[0].cusa);
    var version = game.latestVersion || game.version;

    setText("detailCusa", cusa ? String(cusa).replace(/^(?:CUSA\s*:?\s*)+/i, "CUSA") : "CUSA não informado");

    setText("detailVersion",
        version ? "Versão mais recente: " + version : "");

    setText("detailDescription", game.description || "");

    renderPackages(game, 0);

    el("gameDetails").classList.add("visible");
    el("gameDetails").scrollTop = 0;
    updateCatalogTop();
}

function closeGame() {
    el("gameDetails").classList.remove("visible");
    updateCatalogTop();
}

function renderPackages(game, activeIndex) {
    var sections = [
        {title: "Jogo base", items: game.base},
        {title: "Atualizações", items: game.updates},
        {title: "DLCs", items: game.dlcs}
    ];

    var tabs = el("packageTabs");
    var container = el("gamePackages");

    tabs.innerHTML = "";
    container.innerHTML = "";

    sections.forEach(function(section, index) {
        var items = Array.isArray(section.items)
            ? section.items : [];

        var button = document.createElement("button");

        button.textContent =
            section.title + " (" + items.length + ")";

        button.className =
            index === activeIndex ? "selected" : "";

        button.onclick = function() {
            renderPackages(game, index);
        };

        tabs.appendChild(button);
    });

    var items = sections[activeIndex].items;

    if (!Array.isArray(items) || !items.length) {
        var empty = document.createElement("div");

        empty.className = "package-empty";
        empty.textContent = "Ainda indisponível";

        container.appendChild(empty);
        return;
    }

    items.forEach(function(item) {
        var card = document.createElement("div");
        card.className = "package-card";

        var name = document.createElement("strong");
        name.textContent =
            item.name || game.name || game.title;

        var info = document.createElement("div");
        info.className = "package-meta";

        [
            ["CUSA", item.cusa],
            ["Versão", item.version],
            ["Tamanho", item.size],
            ["Firmware", item.firmware],
            ["Servidor", item.server]
        ].forEach(function(field) {
            if (field[1]) {
                var line = document.createElement("div");
                line.textContent = field[0] + ": " + field[1];
                info.appendChild(line);
            }
        });

        var button = document.createElement("button");
        button.className = "full red";

        var available =
            /^https:\/\/[^/\s]+\/.+/i.test(item.directUrl || "");

        button.textContent = available
            ? "Baixar no PS4" : "Indisponível";

        button.disabled = !available;

        button.onclick = function() {
            startRemoteDownload(game, item);
        };

        card.appendChild(name);
        card.appendChild(info);
        card.appendChild(button);
        container.appendChild(card);
    });
}

function startRemoteDownload(game, item) {
    if (!connected) { alert("Conecte seu PS4 primeiro."); showPage("console"); return; }
    var url = String(item.directUrl || "").trim();
    if (!/^https:\/\/[^/\s]+\/.+/i.test(url)) { alert("Este pacote está indisponível."); return; }
    try { PlayZone.openHosting(url); } catch (error) { alert("Não foi possível abrir a hospedagem."); }
}

function onRemoteTask(task) {
    if (!pendingDownload) return;

    pendingDownload.task_id = Number(task.task_id);
    pendingDownload.ip = task.ip;
}

function onRemoteStatus(message) {
    if (message.indexOf("Enviando solicitacao") === 0) {
        setText("transferStatus",
            "Enviando solicitação ao PS4...");
        return;
    }

    var success =
        message.indexOf("Solicitacao aceita") === 0;

    remoteBusy = false;

    setText("transferStatus", success
        ? "Solicitação aceita pelo PS4!"
        : message);

    if (pendingDownload) {
        pendingDownload.active =
            success && pendingDownload.task_id >= 0;

        pendingDownload.status = success
            ? pendingDownload.active
                ? "Aguardando progresso"
                : "Solicitação aceita"
            : "Falha na solicitação";

        downloadHistory.unshift(pendingDownload);

        pendingDownload = null;

        saveHistory();
        renderHistory();
        pollDownloads();
    }
}

function taskKey(item) {
    return item.ip + ":" + item.task_id;
}

function pollDownloads() {
    if (!connected) return;

    var ip = el("ip").value.trim();

    downloadHistory.forEach(function(item) {
        if (!item.active ||
            item.ip !== ip ||
            item.task_id < 0) return;

        var key = taskKey(item);

        if (polling[key]) return;

        polling[key] = true;

        try {
            PlayZone.getTaskProgress(
                item.ip, item.task_id
            );
        } catch (error) {
            delete polling[key];
        }
    });
}

function onTaskProgress(data) {
    var key = data.ip + ":" + data.task_id;

    delete polling[key];

    var item = downloadHistory.find(function(entry) {
        return entry.active &&
            entry.task_id === Number(data.task_id) &&
            entry.ip === data.ip;
    });

    if (!item) return;

    if (!data.available) {
        item.status = "Aguardando atualização do console";
        item.speed = null;
        item.remaining = -1;

        delete samples[key];

        saveHistory();
        renderHistory();
        return;
    }

    var previous = samples[key];

    var downloaded = Number(data.downloaded) || 0;
    var total = Number(data.total) || 0;
    var timestamp = Number(data.timestamp) || Date.now();

    item.speed = null;

    if (previous && previous.total === total) {
        var elapsed =
            (timestamp - previous.timestamp) / 1000;

        var difference =
            downloaded - previous.downloaded;

        if (elapsed > 0 && difference >= 0) {
            item.speed = difference / elapsed;
        }
    }

    samples[key] = {
        downloaded: downloaded,
        total: total,
        timestamp: timestamp
    };

    item.downloaded = downloaded;
    item.total = total;
    item.percent = total > 0
        ? Math.max(0, Math.min(100, downloaded / total * 100))
        : Number(data.percent);
    item.remaining = -1;
    if (total > downloaded && item.speed > 0) {
        item.remaining = (total - downloaded) / item.speed;
    } else if (total > downloaded && Number(data.eta_seconds) > 0) {
        item.remaining = Number(data.eta_seconds);
    }

    if (data.state === "completed" && data.verified) {
        item.status = "Download concluído"; item.active = false; item.speed = null; item.remaining = -1;
    } else if (data.state === "cancelled") {
        item.status = "Cancelado"; item.active = false;
    } else if (Number(data.error || 0) !== 0) {
        item.status = "Erro informado pelo console";
        item.active = false;
        item.speed = null;
    } else if (Number(data.installing) === 100) {
        item.status = "Cópia local concluída";
        item.speed = null;
        item.remaining = -1;
    } else if (Number(data.installing) > 0 &&
               Number(data.installing) < 100) {

        item.status = "Instalando no PS4";
    } else if (item.percent >= 100) {
        item.status = "Download completo • Verificando instalação";
        item.speed = null;
        item.remaining = -1;
    } else if (item.percent >= 0) {
        item.status = "Baixando no console";
    } else {
        item.status = "Preparando download";
    }

    saveHistory();
    renderHistory();
}

function formatBytes(bytes) {
    if (!Number.isFinite(bytes) || bytes < 0) {
        return "—";
    }

    if (bytes >= 1000000000) {
        return (bytes / 1000000000)
            .toFixed(2).replace(".", ",") + " GB";
    }

    if (bytes >= 1000000) {
        return (bytes / 1000000)
            .toFixed(1).replace(".", ",") + " MB";
    }

    return (bytes / 1000).toFixed(1) + " KB";
}

function formatTime(seconds) {
    if (!Number.isFinite(seconds) || seconds < 0) {
        return "Calculando...";
    }

    var minutes = Math.ceil(seconds / 60);

    if (minutes >= 60) {
        return Math.floor(minutes / 60) + "h " +
            (minutes % 60) + "min restantes";
    }

    return minutes + " min restantes";
}

function saveHistory() {
    try {
        localStorage.setItem(
            "playzone_downloads",
            JSON.stringify(downloadHistory)
        );
    } catch (error) {}
}

function loadHistory() {
    try {
        var data = JSON.parse(
            localStorage.getItem("playzone_downloads") || "[]"
        );

        downloadHistory = Array.isArray(data) ? data : [];

        downloadHistory.forEach(function(item) {
            item.speed = null;
            item.remaining = -1;
        });

    } catch (error) {
        downloadHistory = [];
    }
}

function makeElement(tag, className, text) {
    var node = document.createElement(tag);

    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;

    return node;
}

function renderHistory() {
    var container = el("downloadHistory");

    if (!container) return;

    container.innerHTML = "";

    var active = downloadHistory.filter(function(item) {
        return item.active;
    });

    setText("activeCount",
        active.length + " download(s) em acompanhamento");

    if (!downloadHistory.length) {
        container.appendChild(makeElement(
            "div", "package-empty",
            "Nenhum download solicitado."
        ));
        return;
    }

    var ordered = active.concat(
        downloadHistory.filter(function(item) {
            return !item.active;
        })
    );

    ordered.forEach(function(item) {
        var card = makeElement("div", "package-card");
        var header = makeElement("div", "download-header");

        if (item.cover) {
            var img = makeElement("img", "download-cover");
            img.src = item.cover;

            img.onerror = function() {
                img.style.display = "none";
            };

            header.appendChild(img);
        }

        var details = makeElement("div", "download-details");

        details.appendChild(makeElement(
            "strong", "", item.name
        ));

        details.appendChild(makeElement(
            "div", "package-meta",
            ["PS4", item.version, item.size]
                .filter(Boolean).join(" • ")
        ));

        var status = makeElement(
            "div", "status", item.status
        );

        status.style.color = item.active
            ? "#ff404b" : "#aaa";

        details.appendChild(status);

        header.appendChild(details);
        card.appendChild(header);

        if (item.active && item.percent >= 0) {
            var percent = Math.max(
                0, Math.min(100, item.percent)
            );

            var line = makeElement("div", "download-stats");

            line.appendChild(makeElement(
                "span", "",
                formatBytes(item.downloaded) + " / " +
                formatBytes(item.total)
            ));

            line.appendChild(makeElement(
                "strong", "", percent + "%"
            ));

            card.appendChild(line);

            var progress = makeElement(
                "div", "download-progress"
            );

            var bar = makeElement(
                "div", "download-progress-bar"
            );

            bar.style.width = percent + "%";

            progress.appendChild(bar);
            card.appendChild(progress);

            var metrics = makeElement(
                "div", "download-stats"
            );

            metrics.appendChild(makeElement(
                "span", "",
                item.speed == null
                    ? "Calculando velocidade..."
                    : formatBytes(item.speed) + "/s"
            ));

            metrics.appendChild(makeElement(
                "span", "",
                formatTime(item.remaining)
            ));

            card.appendChild(metrics);
        }

        if (item.active && !connected) {
            card.appendChild(makeElement(
                "p", "status",
                "Reconecte o PS4 para atualizar o progresso."
            ));
        }

        if (item.active) {
            var stop = makeElement(
                "button", "clear-button",
                "Parar acompanhamento"
            );

            stop.onclick = function() {
                if (!confirm(
                    "Parar apenas o acompanhamento no celular? " +
                    "O download continuará no PS4."
                )) return;

                item.active = false;
                item.status = "Acompanhamento encerrado";

                saveHistory();
                renderHistory();
            };

            card.appendChild(stop);
        }

        container.appendChild(card);
    });
}

function clearHistory() {
    if (remoteBusy) return;

    if (!confirm("Limpar histórico de solicitações antigas?")) {
        return;
    }

    downloadHistory = downloadHistory.filter(function(item) {
        return item.active;
    });

    saveHistory();
    renderHistory();
}

function syncIp(value) {
    if (el("ip")) el("ip").value = value;
    if (el("homeIp")) el("homeIp").value = value;

    try {
        localStorage.setItem("playzone_ip", value);
    } catch (error) {}

    resetConnection();
}

function resetConnection() {
    if (connecting) return;

    connected = false;
    samples = {};

    try {
        PlayZone.disconnect();
    } catch (error) {}

    setStatus("Desconectado");
    updateConnectionUI();
}

function setStatus(message) {
    setText("status", message);
    setText("homeStatus", message);
}

function updateConnectionUI() {
    var label = connecting
        ? "Conectando..."
        : connected ? "✓ Conectado" : "Conectar";

    setText("connectLabel", label);
    setText("consoleConnect", label);

    ["homeConnect", "consoleConnect"].forEach(function(id) {
        if (el(id)) {
            el(id).classList.toggle("connected", connected);
            el(id).disabled = connecting;
        }
    });

    ["homeIp", "ip"].forEach(function(id) {
        if (el(id)) el(id).disabled = connecting;
    });

    setText("homeConsoleLabel",
        connected ? "PS4 conectado" : "Conectar ao PS4");
}

function connectPS4() {
    if (connecting) return;

    var ip = el("ip").value.trim();

    if (!ip) {
        setStatus("Digite o IP do seu PS4.");
        return;
    }

    connected = false;
    connecting = true;

    updateConnectionUI();
    setStatus("Conectando ao PS4...");

    try {
        PlayZone.connect(ip, "12800");
    } catch (error) {
        connecting = false;
        setStatus("Erro ao conectar.");
        updateConnectionUI();
    }
}

function connect() {
    connectPS4();
}

function initialize() {
    var observer = new MutationObserver(function() {
        var message = el("status").textContent.trim();
        var normalized = normalizeText(message);

        setText("homeStatus", message);

        if (/desconectado|erro|falha/.test(normalized)) {
            connected = false;
 
            connecting = false;
        } else if (/\bconectado\b/.test(normalized)) {
            connected = true;
            connecting = false;
            pollDownloads();
        }

        updateConnectionUI();
        renderHistory();
    });

    observer.observe(el("status"), {
        childList: true,
        characterData: true,
        subtree: true
    });

    try {
        var savedIp =
            localStorage.getItem("playzone_ip") || "";

        if (el("ip")) el("ip").value = savedIp;
        if (el("homeIp")) el("homeIp").value = savedIp;

    } catch (error) {}

    updateConnectionUI();
    loadHistory();
    loadCatalog();
    renderHistory();

    setInterval(function(){pollDownloads();}, 3000);
}

if (document.readyState === "loading") {
    document.addEventListener(
        "DOMContentLoaded", initialize
    );
} else {
    initialize();
}

    /* PLAYZONE — VISUAL UPDATE 2.0 */

(function() {

    var themes = {
        "ghost-of-tsushima": "#d5ae54",
        "red-dead-redemption-2": "#e62929",
        "god-of-war-ragnarok": "#76b8e1",
        "gta-v": "#65ad55",
        "resident-evil-4": "#b39a78",
        "gran-turismo-7": "#448aff",
        "the-last-of-us-part-ii": "#739b50",
        "2048-ps4": "#e5ad42"
    };

    var style = document.createElement("style");

    style.textContent = `
    #gameDetails {
        --accent: #ed101c;
        background: #080809;
        padding: 15px 14px 30px;
    }

    #gameDetails .detail-background {
        position: fixed;
        height: 100%;
        background-position: center top;
        background-size: cover;
        opacity: .65;
    }

    #gameDetails .detail-content {
        position: relative;
        z-index: 2;
    }

    #gameDetails .detail-top {
        margin-bottom: 25px;
    }

    #gameDetails .detail-top button {
        padding: 9px 12px;
        background: #101010b0;
        border-color: #ffffff25;
    }

    #gameDetails .detail-top .logo {
        font-size: 25px;
    }

    #gameDetails .logo span {
        color: var(--accent);
    }

    #gameDetails .detail-header {
        gap: 14px;
        align-items: center;
    }

    #gameDetails .detail-header img {
        width: 32%;
        max-width: 145px;
        object-fit: cover;
        border: 1px solid var(--accent);
        border-radius: 9px;
        box-shadow: 0 8px 25px #0009;
    }

    #gameDetails .detail-info h2 {
        font-size: 21px;
        line-height: 1.15;
        font-weight: 900;
        text-transform: uppercase;
        margin: 10px 0;
    }

    #gameDetails .detail-info p {
        font-size: 12px;
        margin: 8px 0;
        color: #d0d0d0;
    }

    #detailCategory {
        color: var(--accent) !important;
        font-weight: bold;
    }

    #gameDetails .platform-tag {
        background: #080809b0;
        border-color: #ffffff35;
        font-size: 11px;
    }

    #gameDetails .description {
        border-left-color: var(--accent);
        margin: 24px 0;
        font-size: 13px;
        color: #ddd;
    }

    #gameDetails .package-tabs {
        gap: 6px;
    }

    #gameDetails .package-tabs button {
        background: #151515df;
        padding: 13px 3px;
        font-size: 11px;
    }

    #gameDetails .package-tabs .selected {
        background: linear-gradient(
            145deg,
            var(--accent),
            #171717
        ) !important;

        border-color: var(--accent) !important;
        color: white;
    }

    #gameDetails .package-card {
        background: #101012e8;
        border: 1px solid #ffffff22;
        display: flex;
        align-items: center;
        gap: 10px;
        padding: 12px;
    }

    #gameDetails .package-card strong {
        font-size: 13px;
    }

    #gameDetails .package-card .package-meta {
        font-size: 11px;
        margin: 6px 0 0;
        line-height: 1.6;
    }

    #gameDetails .package-card button {
        width: auto;
        min-width: 98px;
        max-width: 115px;
        padding: 12px 8px;
        background: var(--accent);
        border-color: var(--accent);
        color: #090909;
        font-size: 12px;
        font-weight: 800;
    }

    .pz-package-info {
        flex: 1;
        min-width: 0;
    }

    .pz-package-icon {
        width: 32px;
        height: 38px;
        flex-shrink: 0;
        display: flex;
        align-items: center;
        justify-content: center;
        border: 1px solid #ffffff25;
        border-radius: 7px;
        color: var(--accent);
    }

    #transfers .notice {
        display: none;
    }

    #transfers .panel {
        padding: 0;
        background: none;
        border: 0;
        margin: 0 0 15px;
    }

    #transfers .panel .connection-title,
    #transfers .panel .full {
        display: none;
    }

    #transferStatus {
        font-size: 11px;
        color: #999;
        margin: 0;
    }

    #transfers .history-header {
        margin: 15px 0 10px;
    }

    #transfers .package-card {
        background: #151517;
        border-color: #2c2c30;
        padding: 12px;
        margin-bottom: 10px;
        border-radius: 11px;
    }

    #transfers .download-header {
        gap: 11px;
        align-items: flex-start;
    }

    #transfers .download-cover,
    .pz-cover-placeholder {
        width: 64px;
        height: 92px;
        border-radius: 6px;
        flex-shrink: 0;
        object-fit: cover;
    }

    .pz-cover-placeholder {
        display: flex;
        align-items: center;
        justify-content: center;
        background: #252528;
        color: #aaa;
        font-size: 22px;
    }

    .pz-cover-placeholder svg {
        width: 28px;
        height: 28px;
    }

    #transfers .download-details {
        min-width: 0;
    }

    #transfers .download-details strong {
        font-size: 13px;
    }

    #transfers .download-details .package-meta {
        font-size: 10px;
        margin: 5px 0;
    }

    #transfers .download-stats {
        font-size: 10px;
        margin-top: 8px;
        gap: 4px;
        flex-wrap: wrap;
    }

    #transfers .download-stats strong {
        font-size: 11px;
        color: #facc15;
    }

    #transfers .download-progress {
        height: 5px;
        margin-top: 6px;
    }

    #transfers .download-progress-bar {
        background: linear-gradient(
            90deg,
            #e9aa00,
            #ffdf45
        );
    }

    .pz-download-group {
        font-size: 14px;
        color: #dedede;
        margin: 21px 0 10px;
    }

    .pz-stop {
        font-size: 10px;
        padding: 5px 0;
        margin-top: 6px;
    }

    .pz-success {
        color: #4ade80 !important;
    }

    .pz-error {
        color: #ff525c !important;
    }

    .pz-active {
        color: #facc15 !important;
    }

    .pz-check {
        color: #4ade80;
        font-size: 21px;
        font-weight: bold;
    }
    `;

    document.head.appendChild(style);


    /* TEMAS DOS JOGOS */

    var oldOpenGame = openGame;

    openGame = function(game) {

        oldOpenGame(game);

        var theme = game.theme || {};

        var color =
            theme.accent ||
            themes[game.id] ||
            "#ed101c";

        if (!/^#[0-9a-f]{6}$/i.test(color)) {
            color = "#ed101c";
        }

        el("gameDetails").style.setProperty(
            "--accent", color
        );

        var background =
            theme.background ||
            game.background ||
            game.cover ||
            "";

        var gradient =
            "linear-gradient(180deg," +
            color + "25," +
            "#080809b8 45%," +
            "#080809 92%)";

        el("detailBackground")
            .style.backgroundImage = background
            ? gradient + ",url(" +
              JSON.stringify(background) + ")"
            : gradient;

        el("gameDetails").scrollTop = 0;
    };


    /* DETALHES DOS PACOTES */

    var oldRenderPackages = renderPackages;

    renderPackages = function(game, index) {

        oldRenderPackages(game, index);

        el("gamePackages")
            .querySelectorAll(".package-card")
            .forEach(function(card) {

                var name =
                    card.querySelector("strong");

                var meta =
                    card.querySelector(".package-meta");

                var button =
                    card.querySelector("button");

                if (!name || !meta || !button) {
                    return;
                }

                var icon = makeElement(
                    "div", "pz-package-icon"
                );

                icon.innerHTML =
                    '<svg viewBox="0 0 24 24">' +
                    '<path d="M12 2 22 7v10l-10 5-10-5V7Z"/>' +
                    '<path d="m2 7 10 5 10-5M12 12v10"/>' +
                    '</svg>';

                var info = makeElement(
                    "div", "pz-package-info"
                );

                info.appendChild(name);
                info.appendChild(meta);

                card.insertBefore(icon, button);
                card.insertBefore(info, button);

                if (!button.disabled) {
                    button.textContent =
                        "Baixar no PS4";
                }
            });
    };


    /* PROGRESSO E CONCLUSAO */

    var oldTaskProgress = onTaskProgress;

    onTaskProgress = function(data) {

        oldTaskProgress(data);

        if (
            data.available &&
            Number(data.error) === 0 &&
            Number(data.installing) === 100
        ) {

            var item = downloadHistory.find(
                function(entry) {

                    return entry.active &&
                        entry.ip === data.ip &&
                        entry.task_id ===
                            Number(data.task_id);
                }
            );

            if (item) {

                item.active = false;
                item.completed = true;
                item.percent = 100;
                item.speed = null;
                item.remaining = 0;

                item.status =
                    "Cópia local concluída";

                delete samples[taskKey(item)];

                saveHistory();
                renderHistory();
            }
        }
    };


    /* DOWNLOADS COMPACTOS */

    function isCompleted(item) {

        return item.completed === true ||
            item.status ===
                "Cópia local concluída";
    }

    function isFailed(item) {

        return /erro|falha/i.test(
            item.status || ""
        );
    }

    function createCover(item) {

        var placeholder = makeElement(
            "div", "pz-cover-placeholder"
        );

        placeholder.innerHTML =
            '<svg><use href="#gamepad"/></svg>';

        var source = item.cover || "";

        if (!source) {

            var game = games.find(
                function(entry) {

                    var name =
                        entry.name ||
                        entry.title || "";

                    return name &&
                        String(item.name || "")
                            .indexOf(name) === 0;
                }
            );

            if (game) {
                source = game.cover || "";
            }
        }

        if (!source) {
            return placeholder;
        }

        var image = makeElement(
            "img", "download-cover"
        );

        image.alt = item.name || "Capa";
        image.src = source;

        image.onerror = function() {

            if (image.parentNode) {
                image.parentNode.replaceChild(
                    placeholder, image
                );
            }
        };

        return image;
    }

    function createDownloadCard(item) {

        var completed = isCompleted(item);

        var card = makeElement(
            "div", "package-card"
        );

        var header = makeElement(
            "div", "download-header"
        );

        header.appendChild(
            createCover(item)
        );

        var details = makeElement(
            "div", "download-details"
        );

        details.appendChild(
            makeElement(
                "strong", "", item.name
            )
        );

        details.appendChild(
            makeElement(
                "div",
                "package-meta",
                ["PS4", item.version, item.size]
                    .filter(Boolean)
                    .join(" • ")
            )
        );

        var status = makeElement(
            "div",
            "status",
            completed
                ? "Cópia local concluída"
                : item.status
        );

        if (completed) {

            status.classList.add("pz-success");

        } else if (isFailed(item)) {

            status.classList.add("pz-error");

        } else if (item.active) {

            status.classList.add("pz-active");
        }

        details.appendChild(status);

        if (
            item.active &&
            !completed &&
            item.percent >= 0
        ) {

            var percent = Math.max(
                0,
                Math.min(100, item.percent)
            );

            var stats = makeElement(
                "div", "download-stats"
            );

            stats.appendChild(
                makeElement(
                    "span", "",
                    formatBytes(item.downloaded) +
                    " / " +
                    formatBytes(item.total)
                )
            );

            stats.appendChild(
                makeElement(
                    "strong", "",
                    percent + "%"
                )
            );

            details.appendChild(stats);

            var progress = makeElement(
                "div", "download-progress"
            );

            var bar = makeElement(
                "div", "download-progress-bar"
            );

            bar.style.width = percent + "%";

            progress.appendChild(bar);
            details.appendChild(progress);

            if (percent < 100) {

                var metrics = makeElement(
                    "div", "download-stats"
                );

                metrics.appendChild(
                    makeElement(
                        "span", "",
                        item.speed == null
                            ? "Calculando..."
                            : formatBytes(item.speed)
                              + "/s"
                    )
                );

                metrics.appendChild(
                    makeElement(
                        "span", "",
                        formatTime(item.remaining)
                    )
                );

                details.appendChild(metrics);
            }
        }

        if (item.active && !completed) {

            if (!connected) {

                details.appendChild(
                    makeElement(
                        "p", "status",
                        "Reconecte o PS4."
                    )
                );
            }

            var controls=makeElement("div","");
            controls.style.cssText="display:flex;gap:8px;flex-wrap:wrap;margin-top:10px";
            [[item.consoleState==="paused"?"Retomar":"Pausar",item.consoleState==="paused"?"resume":"pause"],["Cancelar","cancel"]].forEach(function(pair){
                var button=makeElement("button","clear-button pz-stop",pair[0]);
                button.onclick=function(){
                    if(!connected){alert("Reconecte o PS4.");return;}
                    if(pair[1]==="cancel"&&!confirm("Cancelar download?"))return;
                    PlayZone.controlDownload(item.ip,pair[1]);
                };
                controls.appendChild(button);
            });
            details.appendChild(controls);
        }

        header.appendChild(details);

        if (completed) {

            header.appendChild(
                makeElement(
                    "span", "pz-check", "✓"
                )
            );
        }

        card.appendChild(header);

        return card;
    }

    renderHistory = function() {

        var container = el("downloadHistory");

        if (!container) return;

        container.innerHTML = "";

        var active = [];
        var completed = [];
        var others = [];

        downloadHistory.forEach(function(item) {

            if (isCompleted(item)) {

                item.active = false;
                item.completed = true;

                completed.push(item);

            } else if (item.active) {

                active.push(item);

            } else {

                others.push(item);
            }
        });

        setText(
            "activeCount",
            active.length
                ? active.length +
                  " download(s) em andamento"
                : "Nenhum download em andamento"
        );

        if (!downloadHistory.length) {

            container.appendChild(
                makeElement(
                    "div",
                    "package-empty",
                    "Nenhum download solicitado."
                )
            );

            return;
        }

        function renderGroup(title, items) {

            if (!items.length) return;

            container.appendChild(
                makeElement(
                    "h3",
                    "pz-download-group",
                    title
                )
            );

            items.forEach(function(item) {

                container.appendChild(
                    createDownloadCard(item)
                );
            });
        }

        renderGroup(
            "Em andamento", active
        );

        renderGroup(
            "Concluídos", completed
        );

        renderGroup(
            "Histórico", others
        );
    };

    renderHistory();

})();


/* PLAYZONE FIX 2.3 */
(function(){
var css=document.createElement("style");
css.textContent="#transfers .download-progress-bar{background:#fff!important}";
document.head.appendChild(css);

onTaskProgress=function(d){
var key=d.ip+":"+d.task_id;
delete polling[key];
var i=downloadHistory.find(function(x){
return x.active&&taskKey(x)===key;
});
if(!i)return;
if(!d.available){
i.status="Aguardando console";
i.speed=null;
i.remaining=-1;
delete samples[key];
}else{
var t=Number(d.total)||0;
var b=Number(d.downloaded)||0;
var n=Number(d.timestamp)||Date.now();
var p=samples[key];
i.speed=p&&p.total===t&&n>p.timestamp&&b>=p.downloaded?(b-p.downloaded)*1000/(n-p.timestamp):null;
samples[key]={total:t,downloaded:b,timestamp:n};
i.total=t;
i.downloaded=b;
i.percent=t>0?Math.min(100,Math.floor(b*100/t)):0;
i.remaining=Number(d.remaining);
if(i.remaining>=4294967295||!Number.isFinite(i.remaining))i.remaining=-1;
i.consoleState=d.state||"";
if(d.state==="paused"){i.status="Pausado";i.speed=null;}
else if(d.state==="cancelled"){i.status="Cancelado";i.active=false;}
else if(Number(d.error)!==0){
i.status="Erro informado pelo console";
i.active=false;
}else if(t>0&&b>=t){
i.status="Download concluído";
i.completed=true;
i.active=false;
i.speed=null;
i.remaining=0;
delete samples[key];
}else{
i.status=t>0?"Baixando no console":"Preparando download";
}
}
saveHistory();
renderHistory();
};
var render=renderHistory;
renderHistory=function(){
render();
el("downloadHistory").querySelectorAll(".pz-success").forEach(function(s){
s.textContent="Download concluído";
});
};

renderHistory();
})();
/* PLAYZONE - ORDEM ALFABETICA */
(function(){
  var original = loadCatalog;
  loadCatalog = function(){
    original();
    games.sort(function(a,b){
      return (a.name||"").localeCompare(
        b.name||"", "pt-BR", {
          sensitivity:"base",
          numeric:true
        }
      );
    });
  };
  games.sort(function(a,b){
    return (a.name||"").localeCompare(
      b.name||"", "pt-BR", {
        sensitivity:"base",
        numeric:true
      }
    );
  });
})();
renderGames();
/* Catalog synchronization */
var catalogSyncPending = false;
function refreshOnlineCatalog(){
  if(catalogSyncPending)return;
  catalogSyncPending=true;
  try{PlayZone.syncCatalog();}catch(e){catalogSyncPending=false;console.warn("Catalog sync unavailable",e);}
  setTimeout(function(){catalogSyncPending=false;},26000);
}
function onCatalogSynced(data){
  catalogSyncPending=false;
  if(!data||!Array.isArray(data.games))return;
  games=data.games.sort(function(a,b){return (a.name||"").localeCompare(b.name||"","pt-BR",{sensitivity:"base",numeric:true});});
  renderCategories();
  renderGames();
}
document.addEventListener("visibilitychange",function(){if(!document.hidden)refreshOnlineCatalog();});
if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",refreshOnlineCatalog);
else refreshOnlineCatalog();

/* PLAYZONE FIX 2.4 */
(function(){
    var nextCheck = {};
    var previousProgress = onTaskProgress;

    pollDownloads = function(){
        if(!connected || document.hidden) return;

        var ip = el("ip").value.trim();
        var now = Date.now();

        downloadHistory.forEach(function(item){
            if(!item.active ||
               item.ip !== ip ||
               item.task_id < 0) return;

            var key = taskKey(item);

            if(polling[key]) return;
            if(now < (nextCheck[key] || 0)) return;
            if(now < (nextCheck[ip] || 0)) return;

            polling[key] = true;
            nextCheck[key] = now + 3000;

            try{
                PlayZone.getTaskProgress(
                    item.ip, item.task_id
                );
            }catch(e){
                delete polling[key];
                nextCheck[ip] = Date.now() + 15000;
            }
        });
    };

    onTaskProgress = function(d){
        previousProgress(d);

        if(!d.available){
            nextCheck[d.ip] = Date.now() + 15000;

            var item = downloadHistory.find(function(x){
                return x.active &&
                taskKey(x) === d.ip + ":" + d.task_id;
            });

            if(item){
                item.status = "Monitoramento pausado";
                saveHistory();
                renderHistory();
            }
        }
    };
})();



function onDownloadControl(d){if(!d.ok)alert("Comando não aceito pelo console.");pollDownloads();}

;(function(){
 const css=document.createElement("style");
 css.textContent=`
 #gameDetails .detail-header img{aspect-ratio:2/3}
 #gameDetails .package-tabs button,#gameDetails .detail-top button{background:linear-gradient(#282828,#121212);box-shadow:inset 0 1px 0 #ffffff20,0 3px 5px #0007}
 #gameDetails .package-tabs .selected{background:linear-gradient(150deg,var(--accent),#252525)!important;border-color:var(--accent)!important}
 #gameDetails .package-card button:not(:disabled){background:linear-gradient(180deg,#ffffff30,#00000025),var(--accent);box-shadow:inset 0 1px 0 #ffffff60,0 3px 5px #0008}
 #gameDetails .pz-package-icon{border-color:var(--accent)}
 #gameDetails .description:empty{display:none}
 #gameDetails .description:not(:empty):before{content:"Descrição";display:block;font-weight:700;color:white;margin-bottom:8px}
 #gameDetails .pz-gallery{margin-top:24px}
 #gameDetails .pz-gallery h3{font-size:16px;margin:0 0 12px}
 #gameDetails .pz-gallery-strip{display:flex;gap:8px;overflow-x:auto;padding-bottom:6px}
 #gameDetails .pz-gallery-strip button{flex:0 0 46%;padding:0;overflow:hidden;border:1px solid #ffffff35;border-radius:9px;background:#151515}
 #gameDetails .pz-gallery-strip img{display:block;width:100%;aspect-ratio:16/9;object-fit:cover}
 #pz-image-viewer{position:fixed;inset:0;z-index:99999;background:#000e;display:flex;align-items:center;justify-content:center;padding:12px}
 #pz-image-viewer img{max-width:100%;max-height:85vh;object-fit:contain}
 #pz-image-viewer button{position:absolute;top:16px;right:16px;background:#222;color:white}
 `;
 document.head.appendChild(css);
 const original=renderPackages;
 renderPackages=function(game,index){
 original.apply(this,arguments);
 let gallery=document.getElementById("pz-gallery");
 if(gallery)gallery.remove();
 if(index!==0)return;
 let urls=Array.isArray(game.screenshots)?game.screenshots:typeof game.screenshots==="string"?game.screenshots.split(/\r?\n/):[];
 urls=urls.filter(u=>typeof u==="string"&&/^https:\/\//i.test(u.trim())).map(u=>u.trim());
 if(!urls.length)return;
 gallery=document.createElement("section");gallery.id="pz-gallery";gallery.className="pz-gallery";
 const heading=document.createElement("h3");heading.textContent="Capturas de tela";gallery.appendChild(heading);
 const strip=document.createElement("div");strip.className="pz-gallery-strip";gallery.appendChild(strip);
 urls.forEach((url,i)=>{
 const b=document.createElement("button");b.setAttribute("aria-label","Ampliar captura "+(i+1));
 const img=document.createElement("img");img.src=url;img.alt="Captura "+(i+1);img.loading="lazy";img.onerror=()=>{b.remove();if(!strip.children.length)gallery.remove()};
 b.appendChild(img);strip.appendChild(b);
 b.onclick=()=>{const v=document.createElement("div");v.id="pz-image-viewer";const large=document.createElement("img");large.src=url;large.alt=img.alt;const close=document.createElement("button");close.textContent="Fechar";close.onclick=()=>v.remove();v.onclick=e=>{if(e.target===v)v.remove()};v.append(large,close);document.body.appendChild(v)};
 });
 document.getElementById("gamePackages").after(gallery);
 };
})();

/* DECK'S V2: edition-aware details, without changing download transport. */
(function(){
 const originalOpen=openGame, originalPackages=renderPackages;
 const normalize=v=>{const m=String(v||"").trim().match(/^(?:CUSA\s*:?\s*)?(\d{5})$/i);return m?"CUSA"+m[1]:"";};
 const status=v=>v===true?"✅":v===false?"❌":v==="na"?"Não se aplica":"Não informado";
 let activeGame=null, selected=null, editions=[];
 function list(g){
   const map=new Map();
   (Array.isArray(g.editions)?g.editions:[]).forEach(e=>{if(!e)return;const id=normalize(e.cusa);if(id&&!map.has(id))map.set(id,Object.assign({},e,{cusa:id}));});
   const legacy=normalize(g.cusa);
   if(legacy&&!map.has(legacy))map.set(legacy,{cusa:legacy,region:g.region,interfacePtBr:g.interfacePtBr,dubPtBr:g.dubPtBr,subPtBr:g.subPtBr});
   ["base","updates","dlcs"].forEach(k=>(Array.isArray(g[k])?g[k]:[]).forEach(p=>{const id=normalize(p&&p.cusa);if(id&&!map.has(id))map.set(id,{cusa:id});}));
   return Array.from(map.values());
 }
 function details(g){
   const e=selected||g;
   setText("detailCategory",g.category||"");
   setText("detailLanguage",["Região: "+(e.region||"Não informado"),"Interface PT-BR: "+status(e.interfacePtBr),"Dublagem PT-BR: "+status(e.dubPtBr),"Legendas PT-BR: "+status(e.subPtBr)].join("\n"));
   setText("detailCusa",selected?selected.cusa:"CUSA não informado");
   setText("detailVersion",[e.baseVersion?"Base: "+e.baseVersion:"",e.updateVersion?"Update: "+e.updateVersion:""].filter(Boolean).join(" • "));
   let root=el("decksEditions");
   if(!root){root=makeElement("div","decks-editions");root.id="decksEditions";el("packageTabs").before(root);}
   root.replaceChildren();
   editions.forEach(e=>{const b=makeElement("button",e===selected?"selected":"",e.cusa+(e.region?" • "+e.region:""));b.setAttribute("aria-pressed",String(e===selected));b.onclick=()=>{selected=e;details(g);renderPackages(g,0);};root.appendChild(b);});
 }
 renderPackages=function(g,index){
   if(g!==activeGame||!selected)return originalPackages(g,index);
   const view=Object.assign({},g);
   ["base","updates","dlcs"].forEach(k=>{view[k]=(Array.isArray(g[k])?g[k]:[]).filter(p=>p&&(normalize(p.cusa)===selected.cusa||(!p.cusa&&editions.length===1&&normalize(g.cusa)===selected.cusa)));});
   return originalPackages(view,index);
 };
 openGame=function(g){activeGame=g;editions=list(g);selected=editions[0]||null;originalOpen(g);details(g);};
 const css=document.createElement("style");css.textContent="#detailLanguage{white-space:pre-line;font-family:Arial,'Noto Color Emoji',sans-serif;line-height:1.7}.decks-editions{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin:16px 0}.decks-editions:empty{display:none}.decks-editions button{font-size:12px;background:#18151e;border-color:#423454}.decks-editions button.selected{border-color:var(--accent)!important;background:#282032!important;color:white!important}";document.head.appendChild(css);
})();

(function(){
 const original=renderGames;
 renderGames=function(){
 const grid=el("gameGrid"),order=el("catalogOrder");
 let area=el("homebrewSections");
 if(!area){area=document.createElement("div");area.id="homebrewSections";grid.after(area);}
 const special=currentCategory==="Homebrews";
 area.hidden=!special;grid.style.display=special?"none":"";
 order.style.visibility=special?"hidden":"visible";
 if(!special){original.apply(this,arguments);return;}
 if(catalogObserver)catalogObserver.disconnect();
 const sentinel=el("catalogSentinel");if(sentinel)sentinel.style.display="none";
 grid.replaceChildren();area.replaceChildren();setText("emptyCatalog","");
 el("gameSearch").placeholder="Pesquisar homebrews e aplicativos...";
 const q=normalizeText(el("gameSearch").value);
 ["Homebrews","Aplicativos"].forEach(function(type,index){
 const items=games.filter(g=>platformCategory(g)===type&&normalizeText(g.name||g.title).includes(q));
 const section=document.createElement("section");section.className="hb-section";
 if(index){const h=document.createElement("h2");h.className="catalog-heading";h.textContent=type;section.append(h);}
 const track=document.createElement("div");track.className="hb-track";section.append(track);
 const dots=document.createElement("div");dots.className="hb-dots";section.append(dots);
 if(!items.length){const p=document.createElement("p");p.textContent="Nenhum item encontrado.";p.className="hb-empty";track.append(p);}
 for(let i=0;i<items.length;i+=3){
 const page=document.createElement("div");page.className="hb-page";
 items.slice(i,i+3).forEach(g=>{const b=document.createElement("button");b.className="hb-card";const icon=document.createElement("div");icon.className="hb-icon";if(g.cover){const img=document.createElement("img");img.loading="lazy";img.src=g.cover;img.alt=g.name||g.title;img.onerror=()=>{img.remove();icon.textContent="▣"};icon.append(img)}else icon.textContent="▣";const label=document.createElement("span");label.textContent=g.name||g.title;b.append(icon,label);b.onclick=()=>openGame(g);page.append(b);});track.append(page);
 const dot=document.createElement("button");dot.className=i===0?"active":"";dot.setAttribute("aria-label","Página "+(i/3+1));dot.onclick=()=>track.scrollTo({left:page.offsetLeft-track.offsetLeft,behavior:"smooth"});dots.append(dot);
 }
 dots.hidden=items.length<=3;
 track.addEventListener("scroll",()=>{const n=Math.round(track.scrollLeft/Math.max(1,track.clientWidth));Array.from(dots.children).forEach((d,i)=>d.classList.toggle("active",i===n));},{passive:true});
 area.append(section);
 });
 };
 const style=document.createElement("style");style.textContent="#home .home-categories{grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:10px}#home .home-categories button{min-height:104px;font-size:14px}#home .home-categories button span{font-size:30px}#catalog .categories{grid-template-columns:repeat(4,minmax(0,1fr))!important}.hb-section{padding:12px 0 20px}.hb-track{display:flex;overflow-x:auto;scroll-snap-type:x mandatory;scrollbar-width:none;position:relative}.hb-track::-webkit-scrollbar{display:none}.hb-page{flex:0 0 100%;display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:9px;scroll-snap-align:start}.hb-card{min-width:0;background:none;border:0;color:white;padding:0;display:flex;flex-direction:column;gap:8px;align-items:center;font-size:12px}.hb-icon{width:100%;aspect-ratio:1;display:grid;place-items:center;background:#202024;border-radius:12px;overflow:hidden;font-size:32px;color:#a16aff}.hb-icon img{width:100%;height:100%;object-fit:cover}.hb-dots{display:flex;justify-content:center;gap:6px;margin:15px 0}.hb-dots[hidden]{display:none}.hb-dots button{width:8px;height:8px;padding:0;border:0;border-radius:50%;background:#555}.hb-dots button.active{background:#a16aff}.hb-empty{width:100%;text-align:center;color:#888;padding:35px 0}";document.head.append(style);
 const home=document.querySelector(".home-categories");if(home){Array.from(home.children).filter(b=>b.textContent.includes("Aplicativos")).forEach(b=>b.remove());}
 renderCategories();
})();
