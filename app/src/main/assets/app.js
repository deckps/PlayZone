var games = [];
var currentCategory = "Todos";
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
    el("nav-" + page).classList.add("active");

    window.scrollTo(0, 0);

    if (page === "catalog") renderGames();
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

function renderCategories() {
    var categories = [
        "Todos", "Ação", "Aventura",
        "RPG", "Esporte", "Corrida", "Terror"
    ];

    games.forEach(function(game) {
        if (game.category &&
            categories.indexOf(game.category) === -1) {
            categories.push(game.category);
        }
    });

    el("categories").innerHTML = "";

    categories.forEach(function(category) {
        var button = document.createElement("button");

        button.textContent = category;
        button.className = category === currentCategory
            ? "selected" : "";

        button.onclick = function() {
            currentCategory = category;
            renderCategories();
            renderGames();
        };

        el("categories").appendChild(button);
    });
}

function renderGames() {
    var grid = el("gameGrid");
    var search = normalizeText(el("gameSearch").value);

    grid.innerHTML = "";

    var filtered = games.filter(function(game) {
        return normalizeText(game.name || game.title)
            .indexOf(search) !== -1 &&
            (currentCategory === "Todos" ||
            game.category === currentCategory);
    });

    setText("emptyCatalog", filtered.length
        ? "" : catalogError || "Nenhum jogo encontrado.");

    filtered.forEach(function(game) {
        var card = document.createElement("button");
        card.className = "game-card";

        var box = document.createElement("div");
        box.className = "cover-box";

        if (game.cover) {
            var img = document.createElement("img");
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

    setText("detailLanguage",
        "Idioma: " + (game.language || "Não informado"));

    var base = Array.isArray(game.base) ? game.base : [];
    var cusa = game.cusa || (base[0] && base[0].cusa);
    var version = game.latestVersion || game.version;

    setText("detailCusa", cusa ? "CUSA: " + cusa : "");

    setText("detailVersion",
        version ? "Versão mais recente: " + version : "");

    setText("detailDescription", game.description || "");

    renderPackages(game, 0);

    el("gameDetails").classList.add("visible");
    el("gameDetails").scrollTop = 0;
}

function closeGame() {
    el("gameDetails").classList.remove("visible");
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
            /^https?:\/\/[^/\s]+\/.+/i.test(item.directUrl || "");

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
    if (remoteBusy) {
        alert("Aguarde a solicitação anterior.");
        return;
    }

    if (!connected) {
        alert("Conecte seu PS4 primeiro.");
        showPage("console");
        return;
    }

    var ip = el("ip").value.trim();
    var url = String(item.directUrl || "").trim();

    if (!/^https?:\/\/[^/\s]+\/.+/i.test(url)) {
        alert("Este pacote está indisponível.");
        return;
    }

    pendingDownload = {
        name: item.name || game.name || game.title,
        cover: game.cover || "",
        size: item.size || "",
        version: item.version || "",
        date: new Date().toISOString(),
        ip: ip,
        task_id: -1,
        percent: -1,
        downloaded: 0,
        total: 0,
        speed: null,
        remaining: -1,
        active: false,
        status: "Enviando solicitação"
    };

    remoteBusy = true;

    showPage("transfers");

    setText("transferStatus",
        "Enviando solicitação ao PS4...");

    try {
        PlayZone.installRemote(ip, url);
    } catch (error) {
        onRemoteStatus("Erro RPI: Falha ao enviar.");
    }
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
    item.percent = Number(data.percent);
    item.remaining = Number(data.remaining);

    if (item.remaining < 0 &&
        item.speed > 0 && total > downloaded) {

        item.remaining =
            (total - downloaded) / item.speed;
    }

    if (Number(data.error) !== 0) {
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

    setInterval(pollDownloads, 3000);
}

if (document.readyState === "loading") {
    document.addEventListener(
        "DOMContentLoaded", initialize
    );
} else {
    initialize();
}

