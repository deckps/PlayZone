
var games = [];
var currentCategory = "Todos";
var connected = false;
var connecting = false;
var remoteBusy = false;
var pendingDownload = null;
var catalogError = "";
var downloadHistory = [];

function el(id) {
    return document.getElementById(id);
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

    if (page === "catalog") {
        renderGames();
    }

    if (page === "transfers") {
        renderHistory();
    }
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
        catalogError = "";
    } catch (error) {
        games = [];
        catalogError = "Não foi possível carregar o catálogo.";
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

    el("emptyCatalog").textContent = filtered.length
        ? "" : catalogError || "Nenhum jogo encontrado.";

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

    if (game.cover) {
        cover.src = game.cover;
    }

    cover.onerror = function() {
        cover.style.display = "none";
    };

    var background = game.background || game.cover || "";

    el("detailBackground").style.backgroundImage = background
        ? "linear-gradient(to bottom,transparent,#080809),url(" +
          JSON.stringify(background) + ")"
        : "none";

    el("detailName").textContent = game.name || game.title;

    el("detailCategory").textContent =
        (game.platform || "PS4") + " • " + (game.category || "");

    el("detailLanguage").textContent =
        "Idioma: " + (game.language || "Não informado");

    var base = Array.isArray(game.base) ? game.base : [];
    var cusa = game.cusa || (base[0] && base[0].cusa);
    var version = game.latestVersion || game.version;

    el("detailCusa").textContent =
        cusa ? "CUSA: " + cusa : "";

    el("detailVersion").textContent =
        version ? "Versão mais recente: " + version : "";

    el("detailDescription").textContent =
        game.description || "";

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

        var fields = [
            ["CUSA", item.cusa],
            ["Versão", item.version],
            ["Tamanho", item.size],
            ["Firmware", item.firmware],
            ["Servidor", item.server]
        ];

        fields.forEach(function(field) {
            if (field[1]) {
                var line = document.createElement("div");

                line.textContent =
                    field[0] + ": " + field[1];

                info.appendChild(line);
            }
        });

        var button = document.createElement("button");

        button.className = "full red";

        var available =
            /^https?:\/\/[^/\s]+\/.+/i.test(
                item.directUrl || ""
            );

        button.textContent = available
            ? "Baixar no PS4"
            : "Indisponível";

        button.disabled = !available;

        if (!available) {
            button.style.opacity = "0.45";
        }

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
        alert("Este pacote ainda está indisponível.");
        return;
    }

    pendingDownload = {
        name: item.name || game.name || game.title,
        size: item.size || "",
        version: item.version || "",
        date: new Date().toISOString(),
        status: "Enviando solicitação"
    };

    remoteBusy = true;

    showPage("transfers");

    setDownloadStatus(
        "Enviando solicitação ao PS4..."
    );

    try {
        PlayZone.installRemote(ip, url);
    } catch (error) {
        onRemoteStatus(
            "Erro RPI: Não foi possível enviar."
        );
    }
}

function setDownloadStatus(message) {
    var status = el("transferStatus");

    if (status) {
        status.textContent = message;
    }
}

function onRemoteStatus(message) {
    if (message.indexOf("Enviando solicitacao") === 0) {
        setDownloadStatus(
            "Enviando solicitação ao PS4..."
        );
        return;
    }

    var success =
        message.indexOf("Solicitacao aceita") === 0;

    remoteBusy = false;

    if (success) {
        setDownloadStatus(
            "Solicitação aceita! Acompanhe o download " +
            "pelas notificações do seu PS4."
        );
    } else {
        setDownloadStatus(message);
    }

    if (pendingDownload) {
        pendingDownload.status = success
            ? "Solicitação aceita"
            : "Falha na solicitação";

        downloadHistory.unshift(pendingDownload);

        downloadHistory = downloadHistory.slice(0, 100);

        pendingDownload = null;

        saveHistory();
        renderHistory();
    }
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
    } catch (error) {
        downloadHistory = [];
    }
}

function renderHistory() {
    var container = el("downloadHistory");

    if (!container) return;

    container.innerHTML = "";

    if (!downloadHistory.length) {
        var empty = document.createElement("div");

        empty.className = "package-empty";
        empty.textContent = "Nenhum download solicitado.";

        container.appendChild(empty);
        return;
    }

    downloadHistory.forEach(function(item) {
        var card = document.createElement("div");
        card.className = "package-card";

        var name = document.createElement("strong");
        name.textContent = item.name;

        var meta = document.createElement("div");
        meta.className = "package-meta";

        meta.textContent = [
            item.version ? "Versão " + item.version : "",
            item.size,
            new Date(item.date).toLocaleString("pt-BR")
        ].filter(Boolean).join(" • ");

        var status = document.createElement("div");
        status.className = "status";
        status.textContent = item.status;

        status.style.color =
            item.status === "Solicitação aceita"
                ? "#70d99a" : "#ed7078";

        card.appendChild(name);
        card.appendChild(meta);
        card.appendChild(status);

        container.appendChild(card);
    });
}

function clearHistory() {
    if (remoteBusy) return;

    if (!confirm("Limpar histórico de downloads?")) {
        return;
    }

    downloadHistory = [];

    saveHistory();
    renderHistory();
}

function syncIp(value) {
    el("ip").value = value;
    el("homeIp").value = value;

    try {
        localStorage.setItem("playzone_ip", value);
    } catch (error) {}

    resetConnection();
}

function resetConnection() {
    if (connecting) return;

    connected = false;

    try {
        PlayZone.disconnect();
    } catch (error) {}

    setStatus("Desconectado");
    updateConnectionUI();
}

function setStatus(message) {
    el("status").textContent = message;
    el("homeStatus").textContent = message;
}

function updateConnectionUI() {
    var label = connecting
        ? "Conectando..."
        : connected ? "✓ Conectado" : "Conectar";

    el("connectLabel").textContent = label;
    el("consoleConnect").textContent = label;

    el("homeConnect").classList.toggle(
        "connected", connected
    );

    el("consoleConnect").classList.toggle(
        "connected", connected
    );

    el("homeConnect").disabled = connecting;
    el("consoleConnect").disabled = connecting;
    el("homeIp").disabled = connecting;
    el("ip").disabled = connecting;
}

function connectPS4() {
    if (connecting) return;

    var ip = el("ip").value.trim();

    if (!ip) {
        setStatus("Digite o IP do seu PS4.");
        return;
    }

    if (typeof PlayZone === "undefined") {
        setStatus("Serviço RPI indisponível.");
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

        el("homeStatus").textContent = message;

        if (/desconectado|erro|falha/.test(normalized)) {
            connected = false;
            connecting = false;
        } else if (
            /\bconectado\b|conexao.*sucesso/.test(normalized)
        ) {
            connected = true;
            connecting = false;
        }

        updateConnectionUI();
    });

    observer.observe(el("status"), {
        childList: true,
        characterData: true,
        subtree: true
    });

    try {
        var savedIp =
            localStorage.getItem("playzone_ip") || "";

        el("ip").value = savedIp;
        el("homeIp").value = savedIp;
    } catch (error) {}

    updateConnectionUI();
    loadHistory();
    loadCatalog();
    renderHistory();
}

if (document.readyState === "loading") {
    document.addEventListener(
        "DOMContentLoaded", initialize
    );
} else {
    initialize();
        }
