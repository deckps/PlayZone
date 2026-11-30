
var games = [];
var currentCategory = "Todos";
var connected = false;
var connecting = false;
var catalogError = "";
var remoteBusy = false;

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
            box.textContent = "Sem capa";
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
        name.textContent = item.name || game.name || game.title;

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
                line.textContent = field[0] + ": " + field[1];
                info.appendChild(line);
            }
        });

        var remoteButton = document.createElement("button");
        remoteButton.className = "full red";
        remoteButton.textContent = "Baixar direto no PS4";

        remoteButton.onclick = function() {
            startRemoteDownload(item);
        };

        var localButton = document.createElement("button");
        localButton.className = "full";
        localButton.textContent = "Selecionar PKG local";
        localButton.style.marginTop = "8px";

        localButton.onclick = function() {
            showPage("transfers");
            selectPkg();
        };

        card.appendChild(name);
        card.appendChild(info);
        card.appendChild(remoteButton);
        card.appendChild(localButton);

        container.appendChild(card);
    });
}

function startRemoteDownload(item) {
    if (remoteBusy) {
        alert("Aguarde a solicitação anterior.");
        return;
    }

    var ip = el("ip").value.trim();

    if (!ip) {
        alert("Informe o IP do PS4 na aba Consoles.");
        return;
    }

    var url = item.directUrl || "";

    if (!url) {
        url = prompt(
            "Informe o link HTTP direto de um PKG autorizado:"
        );
    }

    if (!url) return;

    url = url.trim();

    if (!/^http:\/\/[^/\s]+\/.+/i.test(url)) {
        alert("Informe um link HTTP direto válido.");
        return;
    }

    if (!confirm(
        "Enviar solicitação de instalação ao PS4?\n\n" +
        "Mantenha o Remote Package Installer aberto."
    )) {
        return;
    }

    showPage("transfers");

    remoteBusy = true;

    el("transferStatus").textContent =
        "Enviando solicitação ao PS4...";

    el("progressBar").style.width = "0%";
    el("percent").textContent = "Aguardando RPI";
    el("speed").textContent = "Download pelo console";

    try {
        PlayZone.installRemote(ip, url);
    } catch (error) {
        remoteBusy = false;

        el("transferStatus").textContent =
            "Não foi possível iniciar o RPI.";
    }
}

function onRemoteStatus(message) {
    el("transferStatus").textContent = message;

    if (message.indexOf("Enviando solicitacao") === 0) {
        return;
    }

    remoteBusy = false;

    if (message.indexOf("Solicitacao aceita") === 0) {
        el("percent").textContent = "Solicitação aceita";
        el("speed").textContent = "Acompanhe no PS4";
    } else {
        el("percent").textContent = "Verifique o RPI";
        el("speed").textContent = "--";
    }
}

function syncIp(value) {
    el("ip").value = value;
    el("homeIp").value = value;
    resetConnection();
}

function resetConnection() {
    if (connecting) return;

    connected = false;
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

    el("homeConnect").classList.toggle("connected", connected);
    el("consoleConnect").classList.toggle("connected", connected);

    el("homeConnect").disabled = connecting;
    el("consoleConnect").disabled = connecting;
    el("homeIp").disabled = connecting;
    el("ip").disabled = connecting;
    el("port").disabled = connecting;
}

function connectPS4() {
    if (connecting) return;

    var ip = el("ip").value.trim();
    var port = el("port").value.trim();

    if (!ip) {
        setStatus("Digite o IP do seu PS4.");
        return;
    }

    if (!port || Number(port) < 1 ||
        Number(port) > 65535 ||
        Math.floor(Number(port)) !== Number(port)) {
        setStatus("Porta FTP inválida.");
        return;
    }

    if (typeof PlayZone === "undefined") {
        setStatus("Serviço FTP indisponível.");
        return;
    }

    connected = false;
    connecting = true;

    updateConnectionUI();
    setStatus("Conectando ao PS4...");

    try {
        PlayZone.connect(ip, port);
    } catch (error) {
        connecting = false;
        setStatus("Erro ao conectar.");
        updateConnectionUI();
    }

    setTimeout(function() {
        if (connecting) {
            connecting = false;
            connected = false;
            setStatus("Tempo de conexão esgotado.");
            updateConnectionUI();
        }
    }, 30000);
}

function connect() {
    connectPS4();
}

function selectPkg() {
    if (!connected) {
        el("transferStatus").textContent =
            "Conecte seu PS4 primeiro.";
        return;
    }

    try {
        PlayZone.selectPkg();
    } catch (error) {
        el("transferStatus").textContent =
            "Não foi possível selecionar o arquivo.";
    }
}

function cancelTransfer() {
    if (remoteBusy) {
        alert("Aguarde a resposta do RPI.");
        return;
    }

    try {
        PlayZone.cancelTransfer();
    } catch (error) {
        el("transferStatus").textContent =
            "Não foi possível cancelar.";
    }
}

function updateProgress(percent, speed) {
    var value = Number(percent);

    el("progressBar").style.width =
        Math.min(100, Math.max(0, value)) + "%";

    el("percent").textContent =
        value >= 0 ? value + "%" : "Enviando...";

    el("speed").textContent =
        Number(speed || 0).toFixed(2) + " MB/s";
}

function initialize() {
    var observer = new MutationObserver(function() {
        var message = el("status").textContent.trim();
        var normalized = normalizeText(message);

        el("homeStatus").textContent = message;

        if (!remoteBusy) {
            el("transferStatus").textContent = message;
        }

        if (/desconectado|falha.*conex|erro.*conect|recusad|tempo.*esgotado/.test(normalized)) {
            connected = false;
            connecting = false;
        } else if (/\bconectado\b|conexao.*sucesso/.test(normalized)) {
            connected = true;
            connecting = false;
        } else if (connecting && /erro|falha|nao foi possivel/.test(normalized)) {
            connected = false;
            connecting = false;
        }

        updateConnectionUI();
    });

    observer.observe(el("status"), {
        childList: true,
        characterData: true,
        subtree: true
    });

    updateConnectionUI();
    loadCatalog();
}

if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initialize);
} else {
    initialize();
}
