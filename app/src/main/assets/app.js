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

function dkGenrePt(value){
 const original=String(value||"").trim();
 const key=original.normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[’‘]/g,"'").replace(/[-–—]/g," ").replace(/\s+/g," ").trim();
 const labels={"survival horror":"Terror de sobrevivência","horror":"Terror","terror":"Terror","action adventure":"Ação e aventura","action":"Ação","adventure":"Aventura","stealth":"Furtividade","platform":"Plataforma","platformer":"Plataforma","puzzle platformer":"Plataforma e quebra-cabeças","first person shooter":"Tiro em primeira pessoa","third person shooter":"Tiro em terceira pessoa","tactical shooter":"Tiro tático","shooter":"Tiro","racing simulation":"Simulação de corrida","racing":"Corrida","sports":"Esportes","sport":"Esportes","turn based strategy":"Estratégia por turnos","strategy":"Estratégia","action rpg":"RPG de ação","action role playing":"RPG de ação","role playing":"RPG","rpg":"RPG","point and click adventure":"Aventura point-and-click","simulation":"Simulação","social simulation":"Simulação social","fighting":"Luta","beat 'em up":"Briga de rua","beat em up":"Briga de rua","hack and slash":"Hack and slash","sandbox":"Mundo aberto (sandbox)","survival":"Sobrevivência","rhythm":"Ritmo","puzzle":"Quebra-cabeças","open world":"Mundo aberto","visual novel":"Romance visual","card game":"Jogo de cartas","music":"Música"};
 return labels[key]||original;
}
function dkGenreLabels(raw){return [...new Set((Array.isArray(raw)?raw:[raw]).flatMap(v=>String(v||"").split(/\s*[•·,;|/]\s*/)).map(dkGenrePt).filter(Boolean))]}

function normalizeText(value) {
    return String(value || "")
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .toLowerCase();
}

function loadCatalog() {
    try {
        var data = JSON.parse(PlayZone.getGames());
        games = Array.isArray(data) ? data.filter(g=>g&&g.catalogHidden!==true) : [];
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
 if(/\b(temas?|themes?)\b/.test(c))return "Temas";
 if(c.includes("aplicativo")||c.includes("application"))return "Aplicativos";
 if(c.includes("homebrew"))return "Homebrews";
 return /ps2|playstation 2/i.test(String(game.platform||game.category||""))?"PS2":"PS4";
}
function renderCategories() {
 var root=el("categories");root.innerHTML="";
 [["🎮","PS4"],["🎮","PS2"],["⚒","Homebrews"],["▣","Temas"]].forEach(function(pair){
 var button=document.createElement("button"),icon=document.createElement("span");icon.textContent=pair[0];button.appendChild(icon);button.appendChild(document.createTextNode(pair[1]));
 button.className=pair[1]===currentCategory?"selected":"";
 button.onclick=function(){currentCategory=pair[1];renderCategories();renderGames();};root.appendChild(button);
 });
 var heading=el("catalogHeading");if(heading)heading.textContent=currentCategory==="PS4"||currentCategory==="PS2"?"Jogos de "+currentCategory:currentCategory;
 el("gameSearch").placeholder="Pesquisar "+(currentCategory==="PS4"||currentCategory==="PS2"?"jogos de "+currentCategory:currentCategory.toLowerCase())+"...";
}
function dkThemeKind(g){if(g.dynamic===true)return "dynamic";if(g.dynamic===false)return "static";const t=String(g.themeType||g.type||g.tipo||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase();const n=String(g.name||g.nombre||g.title||g.nome||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase();for(const v of [t,n]){const dy=/\b(?:dynamic|dinamic[oa]s?)\b/.test(v),st=/\b(?:static|estatic[oa]s?)\b/.test(v);if(dy!==st)return dy?"dynamic":"static";if(dy&&st)return ""}return ""}
var dkThemeFilter='all';
var catalogItems=[], catalogLoaded=0, catalogObserver=null;
function renderGames() {
    var grid = el("gameGrid");
    var search = normalizeText(el("gameSearch").value);

    grid.innerHTML = "";

    var filtered = games.filter(function(game) {
        return normalizeText([game.name || game.title, game.cusa, ...["base","updates","dlcs"].flatMap(k => (Array.isArray(game[k]) ? game[k] : []).map(p => p.cusa))].filter(Boolean).join(" "))
            .indexOf(search) !== -1 &&
            (currentCategory === "Todos" ||
            platformCategory(game) === currentCategory || (currentCategory === "Homebrews" && ["Aplicativos"].includes(platformCategory(game))));
    });

    if(currentCategory==="Temas"&&dkThemeFilter!=="all")filtered=filtered.filter(g=>dkThemeKind(g)===dkThemeFilter);
    setText("emptyCatalog", filtered.length
        ? "" : catalogError || "Nenhum jogo encontrado.");

    if(currentCategory==="Homebrews"){const order=["Homebrews","Aplicativos"];filtered.sort((a,b)=>order.indexOf(platformCategory(a))-order.indexOf(platformCategory(b)));}
    catalogItems=filtered; catalogLoaded=0;
    if(catalogObserver)catalogObserver.disconnect();
    appendCatalogBatch();
    var sentinel=el("catalogSentinel");
    if(!sentinel){
      sentinel=document.createElement("button");sentinel.id="catalogSentinel";sentinel.textContent="Carregar mais jogos";sentinel.style.cssText="display:block;margin:18px auto 95px;background:#252525;color:white;border:1px solid #bcbcbc;border-radius:12px;padding:12px";grid.after(sentinel);
      sentinel.onclick=appendCatalogBatch;
    }
    sentinel.hidden=catalogLoaded>=catalogItems.length;
    sentinel.style.display=sentinel.hidden?"none":"block";
    if("IntersectionObserver" in window){catalogObserver=new IntersectionObserver(function(entries){if(entries.some(e=>e.isIntersecting)&&el("catalog").classList.contains("visible")&&!el("gameDetails").classList.contains("visible"))appendCatalogBatch();},{rootMargin:"250px"});catalogObserver.observe(sentinel);}
    // Floating back-to-top button removed.
    updateCatalogTop();
}
function updateCatalogTop(){el("catalogTop")?.remove();}
function dkArtwork(g,kind){
 const keys=kind==="home"?["homeCover","cover","catalogCover"]:kind==="detail"?["detailCover","cover","homeCover","catalogCover"]:["catalogCover","cover","homeCover"];
 return [...new Set(keys.map(k=>g?.[k]).filter(v=>typeof v==="string"&&/^https:\/\//i.test(v.trim())).map(v=>v.trim()))];
}
function dkSetArtwork(img,urls,onFailure){
 let i=0;img.onerror=()=>{i++;if(i<urls.length)img.src=urls[i];else{img.onerror=null;if(onFailure)onFailure()}};
 if(urls.length)img.src=urls[0];else if(onFailure)onFailure();
}
function appendCatalogBatch(){
    var grid=el("gameGrid");
    catalogItems.slice(catalogLoaded,catalogLoaded+30).forEach(function(game,index) {
        if(currentCategory==="Homebrews"){const group=platformCategory(game),prev=catalogItems[catalogLoaded+index-1];if(!prev||platformCategory(prev)!==group){const h=document.createElement("h3");h.textContent=group;h.style.cssText="grid-column:1/-1;margin:16px 0 4px";grid.appendChild(h);}}
        var card = document.createElement("button");
        card.className = "game-card";
        card.dataset.dkGameId=String(game.id);

        var box = document.createElement("div");
        box.className = "cover-box";

        const covers=dkArtwork(game,platformCategory(game)==='Temas'?'home':'catalog');
        if (covers.length) {
            var img = document.createElement("img");
            img.loading = "lazy";
            img.decoding = "async";
            img.alt = game.name || game.title;
            dkSetArtwork(img,covers,()=>{box.textContent=game.name||game.title||"Sem capa"});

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
    if(currentCategory==="Homebrews" && catalogLoaded===catalogItems.length){["Aplicativos"].forEach(function(group){if(!catalogItems.some(g=>platformCategory(g)===group)){const h=document.createElement("h3");h.textContent=group;h.style.cssText="grid-column:1/-1;margin:16px 0 4px";const e=document.createElement("div");e.textContent="Ainda indisponível";e.style.cssText="grid-column:1/-1;color:#aaa";if(group==="Aplicativos"){const next=Array.from(grid.querySelectorAll("h3")).find(n=>n.textContent==="Temas");if(next){grid.insertBefore(h,next);grid.insertBefore(e,next);return;}}grid.append(h,e);}});}
    var sentinel=el('catalogSentinel');if(sentinel){sentinel.hidden=catalogLoaded>=catalogItems.length;sentinel.style.display=sentinel.hidden?'none':'block';}
    var count=el('catalogCount');if(count)count.textContent=catalogItems.length+(currentCategory==='Temas'?' temas disponíveis':' jogos');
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

function dkFichierLink(raw){try{const u=new URL(String(raw||"").trim());if(u.protocol!=="https:"||!["1fichier.com","www.1fichier.com"].includes(u.hostname)||u.username||u.password||u.port||u.pathname!=="/"||!/^\?[A-Za-z0-9_-]+$/.test(u.search)||u.hash)return "";return "https://1fichier.com/"+u.search}catch(e){return ""}}
function dkRemoteServer(raw){return dkFichierLink(raw)?"1Fichier":dkMediaFireLink(raw)?"MediaFire":/^https:\/\/(?:www\.)?mocha\.my\/share\//i.test(String(raw||""))?"Mocha":""}
function dkCopyRemote(raw){const link=dkFichierLink(raw)||dkMediaFireLink(raw)||String(raw||"");if(!dkRemoteServer(link))return;try{PlayZone.copyRemoteLink(link)}catch(e){if(navigator.clipboard)navigator.clipboard.writeText(link).catch(()=>alert("Não foi possível copiar."));else alert("Atualize o Decks.")}}
function dkMediaFireLink(raw){try{const u=new URL(String(raw||"").trim());if(u.protocol!=="https:"||!["mediafire.com","www.mediafire.com"].includes(u.hostname)||u.username||u.password||u.port||!/^\/file\/[A-Za-z0-9_-]+\/[^/]+\.(?:pkg|rar)(?:\/file)?\/?$/i.test(u.pathname))return "";return "https://www.mediafire.com"+u.pathname.replace(/\/+$/,"").replace(/\/file$/,"")+"/file"}catch(e){return ""}}
function startRemoteDownload(game, item) {
    if (!connected) { alert("Conecte seu PS4 primeiro."); showPage("console"); return; }
    var url = String(item.directUrl || "").trim();
    const fichier=dkFichierLink(url);if(fichier){const archive=String(item.archiveFormat||"").toLowerCase()==="rar";if(!confirm(archive?"Baixar RAR no PS4? Extração e instalação manuais.":"Enviar PKG do 1Fichier ao PS4? Servidor experimental."))return;try{PlayZone.sendFichier(fichier,archive)}catch(e){alert("Atualize o Decks para usar o 1Fichier.")}return;}
    const mediafire=dkMediaFireLink(url);if(mediafire){const rar=/\.rar\/file$/i.test(mediafire);if(!confirm(rar?"Baixar RAR no PS4? A extração e a instalação são manuais nesta versão experimental.":"Enviar o PKG do MediaFire ao PS4?"))return;try{PlayZone.sendMediaFire(mediafire)}catch(e){alert("Atualize o Decks para usar o MediaFire.")}return;}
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
        --accent: #888888;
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
        color: #ffffff !important;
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
            "#888888";

        if (!/^#[0-9a-f]{6}$/i.test(color)) {
            color = "#888888";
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
var catalogSyncPending=false, catalogLastChecked=0, catalogManualQueued=false, catalogLastMessage="Catálogo: aguardando sincronização";
function catalogSyncStatus(message){
 catalogLastMessage=message;var label=el("dkCatalogSyncStatus"),button=el("dkCatalogSyncButton");if(label)label.textContent=message;if(button){button.disabled=catalogSyncPending;button.textContent=catalogSyncPending?"Sincronizando…":"Atualizar catálogo";}
}
function refreshOnlineCatalog(manual){
 if(document.hidden&&!manual)return;
 if(catalogSyncPending){if(manual)catalogManualQueued=true;return;}
 if(!manual&&Date.now()-catalogLastChecked<10000)return;
 catalogSyncPending=true;catalogLastChecked=Date.now();catalogSyncStatus("Consultando catálogo…");
 try{if(manual&&typeof PlayZone.syncCatalogFresh==="function")PlayZone.syncCatalogFresh();else PlayZone.syncCatalog();}
 catch(e){catalogSyncPending=false;catalogSyncStatus("Não foi possível sincronizar. Tente novamente.");}
}
function onCatalogSynced(data){
 catalogSyncPending=false;
 if(data&&data.unchanged===true){catalogSyncStatus(catalogLastMessage==="Consultando catálogo…"?"Catálogo sincronizado":catalogLastMessage);if(catalogManualQueued){catalogManualQueued=false;refreshOnlineCatalog(true);}return;}
 if(!data||!Array.isArray(data.games)){catalogSyncStatus("Falha na atualização. Catálogo anterior mantido.");}
 else{
  var next=data.games.filter(g=>g&&g.catalogHidden!==true).sort(function(a,b){return (a.name||"").localeCompare(b.name||"","pt-BR",{sensitivity:"base",numeric:true});});
  var changed=JSON.stringify(next)!==JSON.stringify(games);
  if(changed){
   var oldCount=catalogLoaded,oldY=window.scrollY;
   games=next;
   renderCategories();renderGames();
   if(el("catalog").classList.contains("visible")&&currentCategory!=="Homebrews"&&!el("gameDetails").classList.contains("visible")){
    while(catalogLoaded<oldCount&&catalogLoaded<catalogItems.length){var before=catalogLoaded;appendCatalogBatch();if(catalogLoaded<=before)break;}
    window.scrollTo(0,oldY);
   }
   if(window.dkRefreshOpenEdition){try{window.dkRefreshOpenEdition()}catch(e){console.error("Atualização da ficha",e)}}if(window.dkRefreshOpenTool){try{window.dkRefreshOpenTool()}catch(e){console.error("Atualização do aplicativo",e)}}
  }
  catalogSyncStatus((changed?"Catálogo atualizado":"Catálogo conferido")+" às "+new Date().toLocaleTimeString("pt-BR",{hour:"2-digit",minute:"2-digit",second:"2-digit"}));
 }
 if(catalogManualQueued){catalogManualQueued=false;refreshOnlineCatalog(true);}
}
function dkInstallCatalogSync(){
 refreshOnlineCatalog(false);
}
document.addEventListener("visibilitychange",function(){if(!document.hidden){catalogLastChecked=0;refreshOnlineCatalog(false);}});
window.addEventListener("focus",function(){refreshOnlineCatalog(false)});
setInterval(function(){if(!document.hidden)refreshOnlineCatalog(false);},15000);
if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",dkInstallCatalogSync);
else dkInstallCatalogSync();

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
 el("gameSearch").placeholder="Pesquisar homebrews...";
 const q=normalizeText(el("gameSearch").value);
 ["Homebrews","Aplicativos","Emuladores"].forEach(function(type,index){
 const items=games.filter(g=>platformCategory(g)===type&&normalizeText(g.name||g.title).includes(q));
 const section=document.createElement("section");section.className="hb-section";
 {const h=document.createElement("h2");h.className="catalog-heading hb-heading";h.textContent=type;section.append(h);}
 const track=document.createElement("div");track.className="hb-track";section.append(track);
 const dots=document.createElement("div");dots.className="hb-dots";section.append(dots);
 if(!items.length){const p=document.createElement("p");p.textContent="Nenhum item encontrado.";p.className="hb-empty";track.append(p);}
 if(items.length){
 const key=g=>String(g.id||g.name||g.title), positions=window.dkHbPositions||(window.dkHbPositions={});
 let active=Math.max(0,items.findIndex(g=>key(g)===positions[type]));let startX=0,startY=0,dragging=false,blockClick=0;
 track.classList.add("hb-flow");track.setAttribute("aria-label",type);
 const title=document.createElement("div");title.className="hb-selected-name";section.insertBefore(title,dots);
 const cards=items.map((g,i)=>{const b=document.createElement("button");b.type="button";b.className="hb-flow-card";b.setAttribute("aria-label",g.name||g.title);const icon=document.createElement("div");icon.className="hb-icon";if(g.cover){const img=document.createElement("img");img.src=g.cover;img.alt=g.name||g.title;img.loading="lazy";img.draggable=false;img.onerror=()=>{img.remove();icon.textContent="▣"};icon.append(img)}else icon.textContent="▣";b.append(icon);b.onclick=()=>{if(Date.now()<blockClick)return;if(i===active)openGame(g);else select(i)};track.append(b);return b});
 const points=items.map((g,i)=>{const d=document.createElement("button");d.type="button";d.setAttribute("aria-label","Selecionar "+(g.name||g.title));d.onclick=()=>select(i);dots.append(d);return d});
 function select(i){active=Math.min(items.length-1,Math.max(0,i));positions[type]=key(items[active]);title.textContent=items[active].name||items[active].title;track.style.setProperty("--hb-drag","0%");cards.forEach((b,j)=>{const d=j-active,n=Math.abs(d);b.style.setProperty("--hb-x",(d*78)+"%");b.style.setProperty("--hb-r",(d===0?0:d>0?-28:28)+"deg");b.style.setProperty("--hb-scale",d===0?"1":".76");b.style.zIndex=String(10-Math.min(n,9));b.style.opacity=n===0?"1":n===1?".64":"0";b.style.pointerEvents=n<=1?"auto":"none";b.tabIndex=n<=1?0:-1;b.setAttribute("aria-hidden",String(n>1));b.classList.toggle("active",n===0)});points.forEach((d,j)=>{d.classList.toggle("active",j===active);d.setAttribute("aria-current",j===active?"true":"false")});}
 let swipe=false;
 track.addEventListener("pointerdown",e=>{if(!e.isPrimary)return;startX=e.clientX;startY=e.clientY;dragging=true;swipe=false});
 track.addEventListener("pointermove",e=>{if(!dragging||!e.isPrimary)return;const dx=e.clientX-startX,dy=e.clientY-startY;if(!swipe&&Math.abs(dx)>8&&Math.abs(dx)>Math.abs(dy)*1.25){swipe=true;track.classList.add("hb-dragging");try{track.setPointerCapture(e.pointerId)}catch(_){}}if(swipe){const width=cards[active].offsetWidth||150;let delta=dx/width*100;if(active===0&&delta>0||active===items.length-1&&delta<0)delta*=.28;track.style.setProperty("--hb-drag",Math.max(-78,Math.min(78,delta))+"%")}});
 track.addEventListener("pointercancel",()=>{dragging=false;swipe=false;track.classList.remove("hb-dragging");track.style.setProperty("--hb-drag","0%")});
 track.addEventListener("pointerup",e=>{if(!dragging)return;dragging=false;track.classList.remove("hb-dragging");const dx=e.clientX-startX,dy=e.clientY-startY;if(swipe){blockClick=Date.now()+350;select(Math.abs(dx)>30&&Math.abs(dx)>Math.abs(dy)*1.25?active+(dx<0?1:-1):active)}swipe=false;track.style.setProperty("--hb-drag","0%")});
 track.addEventListener("keydown",e=>{if(e.key==="ArrowLeft"||e.key==="ArrowRight"){e.preventDefault();select(active+(e.key==="ArrowRight"?1:-1));cards[active].focus()}});
 dots.hidden=items.length<=1;select(active);
 }else dots.hidden=true;
 area.append(section);
 });
 };
 const style=document.createElement("style");style.textContent="#home .home-categories{grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:10px}#home .home-categories button{min-height:104px;font-size:14px}#home .home-categories button span{font-size:30px}#catalog .categories{grid-template-columns:repeat(4,minmax(0,1fr))!important}.hb-section{padding:12px 0 20px}.hb-track{display:flex;overflow-x:auto;scroll-snap-type:x mandatory;scrollbar-width:none;position:relative}.hb-track::-webkit-scrollbar{display:none}.hb-page{flex:0 0 100%;display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:9px;scroll-snap-align:start}.hb-card{min-width:0;background:none;border:0;color:white;padding:0;display:flex;flex-direction:column;gap:8px;align-items:center;font-size:12px}.hb-icon{width:100%;aspect-ratio:1;display:grid;place-items:center;background:#202024;border-radius:12px;overflow:hidden;font-size:32px;color:#bcbcbc}.hb-icon img{width:100%;height:100%;object-fit:cover}.hb-dots{display:flex;justify-content:center;gap:6px;margin:15px 0}.hb-dots[hidden]{display:none}.hb-dots button{width:8px;height:8px;padding:0;border:0;border-radius:50%;background:#555}.hb-dots button.active{background:#bcbcbc}.hb-empty{width:100%;text-align:center;color:#888;padding:35px 0}";document.head.append(style);
 const home=document.querySelector(".home-categories");if(home){Array.from(home.children).filter(b=>b.textContent.includes("Aplicativos")).forEach(b=>b.remove());}
 renderCategories();
})();

/* Approved detail layout */
(function(){
const open=openGame,close=closeGame,oldPackages=renderPackages;
let game=null,edition=null,editions=[],audio=null;
const norm=v=>{const m=String(v||"").match(/^(?:CUSA\s*)?(\d{5})$/i);return m?"CUSA"+m[1]:""};
const node=(tag,cls,txt)=>{const n=document.createElement(tag);n.className=cls||"";if(txt)n.textContent=txt;return n};
const url=v=>{try{const u=new URL(v);return u.protocol==="https:"?u.href:""}catch(e){return ""}};
const paths={category:'<rect x="3" y="6" width="18" height="12" rx="4"/><path d="M7 12h6m-3-3v6M16 10h.01M18 14h.01"/>',region:'<circle cx="12" cy="12" r="9"/><ellipse cx="12" cy="12" rx="4" ry="9"/><path d="M3 12h18M5 7h14M5 17h14"/>',dub:'<rect x="9" y="2" width="6" height="13" rx="3"/><path d="M5 10v2a7 7 0 0 0 14 0v-2M12 19v3M8 22h8"/>',sub:'<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M6 12h4m3 0h5M6 15h7m3 0h2"/>',size:'<rect x="3" y="4" width="18" height="16" rx="3"/><path d="M3 15h18M7 17.5h.01M10 17.5h.01"/><circle cx="12" cy="9" r="2.5"/>',sound:'<path d="M3 9h4l5-4v14l-5-4H3zM16 8a6 6 0 0 1 0 8M19 5a10 10 0 0 1 0 14"/>',mute:'<path d="M3 9h4l5-4v14l-5-4H3zM16 9l6 6m0-6-6 6"/>'};
function svg(p,cls){const n=node("span",cls||"dk-icon");n.innerHTML='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">'+p+'</svg>';return n}
function status(v){let k=v===true?"yes":v===false?"no":v==="na"?"na":"unknown";let d={yes:["Disponível","M7.5 12l3 3 6-7"],no:["Indisponível","M9 9l6 6m0-6-6 6"],na:["Não se aplica","M8 12h8"],unknown:["Não informado","M9 9a3 3 0 1 1 5 2.2c-1.3 1-2 1.5-2 3M12 17h.01"]}[k];let n=svg('<circle cx="12" cy="12" r="9"/><path d="'+d[1]+'"/>',"dk-status "+k);n.title=d[0];n.setAttribute("aria-label",d[0]);n.onclick=()=>alert(d[0]);return n}
function stop(){if(audio){audio.pause();audio.removeAttribute("src");audio.load();audio=null}}
function dkRegion(value,short=false){
 const original=String(value??"").trim();
 if(!original)return "Não informado";
 const key=original.normalize("NFD").replace(/[\u0300-\u036f]/g,"").toUpperCase().replace(/[._-]/g," ").replace(/\s+/g," ").trim();
 const groups=[
  [["USA","US","U S","U S A","ESTADOS UNIDOS","UNITED STATES","AMERICA","AMERICAS","AMERICA DO NORTE","NORTH AMERICA"],"América","USA"],
  [["EUR","EU","EUROPA","EUROPE"],"Europa","EUR"],
  [["JPN","JP","JAPAO","JAPAN"],"Japão","JPN"],
  [["ASIA","ASIAN"],"Ásia","ASIA"]
 ];
 const match=groups.find(g=>g[0].includes(key));
 return match?match[short?2:1]:original;
}

function dkCusa(v){const m=String(v||'').trim().match(/^(?:CUSA\s*)?(\d{5})$/i);return m?'CUSA'+m[1]:''}
function dkEditionRecords(g){
 const map=new Map(),primary=dkCusa(g?.cusa);
 const keys=['region','size','dubPtBr','subPtBr','interfacePtBr','baseVersion','updateVersion','firmware','audioLanguages','subtitleLanguages'];
 function add(c,src,overwrite){c=dkCusa(c);if(!c)return;const e=map.get(c)||{cusa:c};for(const k of keys)if(Object.prototype.hasOwnProperty.call(src,k)&&src[k]!==undefined&&(overwrite||e[k]===undefined))e[k]=src[k];map.set(c,e)}
 if(primary)add(primary,g,false);
 for(const p of (g?.base||[]))if(p)add(p.cusa,p,false);
 for(const k of ['updates','dlcs'])for(const p of (g?.[k]||[]))if(p)add(p.cusa,{},false);
 for(const e of (g?.editions||[]))if(e)add(e.cusa,e,true);
 const result=[...map.values()];
 const variants=new Map();
 const variantKey=v=>String(v||"").trim().toLowerCase();
 function addVariant(c,name,src){c=dkCusa(c);name=String(name||"").trim();if(!c||!name)return;const key=c+"|"+variantKey(name),e={...(map.get(c)||{cusa:c}),...(variants.get(key)||{}),...src,cusa:c,variant:name};variants.set(key,e)}
 for(const e of (g?.editionVariants||[]))if(e)addVariant(e.cusa,e.name||e.variant,e);
 for(const k of ["base","updates","dlcs"])for(const p of (g?.[k]||[]))if(p?.variant)addVariant(p.cusa,p.variant,{});
 return result.concat([...variants.values()]);
}

function dkBaseSizes(){return [...new Set(packages("base").map(p=>String(p.size??"").trim()).filter(s=>s&&!/^(?:não informado|nao informado|n\/a|—|-)$/i.test(s)))]}
function dkEditionSize(){const sizes=dkBaseSizes(),e=edition||game;return sizes.length?sizes.join(" / "):String(e.size||"").trim()||((!edition||edition.cusa===norm(game.cusa))?String(game.size||"").trim():"")||"Não informado"}
function rows(){let e=edition||game,root=el("detailLanguage");root.replaceChildren();[["category","Categoria",game.category||"Não informado"],["region","Região",dkRegion(e.region)],["dub","Dublagem",e.dubPtBr],["sub","Legendas",e.subPtBr],["size","Tamanho",dkEditionSize()]].forEach(([k,label,v])=>{let row=node("div","dk-row");row.append(svg(paths[k]));let caption=node("span","dk-info-label",label);if(k==="dub"||k==="sub"){caption.append(document.createTextNode(" "),node("b","","PT-BR"));row.append(caption,status(v))}else if((k==="size"||k==="region")&&dkMissingInfo(v))row.append(caption,status(null));else row.append(caption,node("b","dk-value",v));root.append(row)})}
function dkVariantKey(v){return String(v||"").trim().toLowerCase()}
function dkEditionPackages(g,k,e){return (Array.isArray(g[k])?g[k]:[]).filter(p=>p&&(!e||(norm(p.cusa)===e.cusa||(!p.cusa&&norm(g.cusa)===e.cusa))&&dkVariantKey(p.variant)===dkVariantKey(e.variant)))}
function packages(k){return dkEditionPackages(game,k,edition)}
function dkCompatibility(p){return ["compatible","incompatible"].includes(p?.compatibility)?p.compatibility:"unknown"}
function dkCompatLabel(v){return v==="compatible"?"Compatível":v==="incompatible"?"Incompatível nos testes":"Não confirmado"}
function dkCompatSummary(items){const values=items.map(dkCompatibility);return values.includes("compatible")?"compatible":values.length&&values.every(v=>v==="incompatible")?"incompatible":"unknown"}
function dkCompatDot(v){const dot=node("span","dk-compat-dot dk-compat-"+v,"●");dot.setAttribute("aria-label",dkCompatLabel(v));dot.title=dkCompatLabel(v);return dot}
function dkServerName(p){return String(p.server||dkRemoteServer(p.directUrl)||"").trim()}
function dkCompatLine(v,cusa){const line=node("span","dk-compat-line");line.append(dkCompatDot(v),document.createTextNode(cusa));return line}
function dkSimplePs4(g){return platformCategory(g)==="PS4"}
// Display catalog metadata only. An existing server label is not a live availability check.
function dkMochaRecord(p){return String(dkServerName(p)).trim().toLowerCase()==="mocha"}
function dkMochaRows(g,e){return ["base","updates","dlcs"].flatMap((key,index)=>dkEditionPackages(g,key,e).filter(dkMochaRecord).map(p=>({p,index,e})))}
function dkVisibleEditions(g){const all=dkEditionRecords(g);return dkSimplePs4(g)?all.filter(e=>dkMochaRows(g,e).length>0):all}
function dkRenderMochaInfo(root){
 const groups=new Map();
 for(const e of editions){if(!groups.has(e.cusa))groups.set(e.cusa,[]);groups.get(e.cusa).push(e)}
 if(!groups.size){root.append(node("div","dk-mocha-panel dk-mocha-empty","Nenhum CUSA com Mocha informado no catálogo."));return}
 const panel=node("div","dk-mocha-panel");
 const doc='<path d="M6 3h8l4 4v14H6zM14 3v5h4"/>';
 const update='<path d="M6 3h8l4 4v5M14 3v5h4M6 3v18h5"/><path d="M21 16a4 4 0 1 0-1 4m1-8v4h-4"/>';
 const dlc='<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M12 8v8M8 12h8"/>';
 const known=v=>!dkMissingInfo(v)?String(v).trim():"";
 for(const [cusa,records] of groups){
  const section=node("section","dk-mocha-section"),header=node("div","dk-mocha-header");
  header.append(node("strong","",cusa),node("span","dk-mocha-region",known(records[0].region)?dkRegion(records[0].region,true):""));
  section.append(header);
  for(const e of records){
   if(e.variant)section.append(node("div","dk-mocha-variant",e.variant));
   const items=dkMochaRows(game,e);
   for(const {p,index} of items){
    const info=dkPackageMetadata(p,index,e,e.cusa===norm(game.cusa)?game.version:"",items.filter(x=>x.index===index).length===1);
    const name=known(p.name),version=known(info.version),generic=/^(?:game\s*base|jogo\s*base|base\s*game|base|game|update(?:s)?|atualizaç(?:ão|ões)|dlc(?:s)?)$/i.test(name);
    let title=index===0?"Jogo base":index===1?"Update":"DLC";
    if(name&&!generic&&name!==(game.name||game.title||"")){
     if(index===2)title=name;
     else if(/^(?:update|atualiza)/i.test(name)&&index===1)title=name;
     else if(/^(?:fix|backport)/i.test(name))title+=" ("+name+")";
     else if(index===0&&!/^(?:game|jogo|base)/i.test(name))title+=" · "+name;
    }
    if(version&&!title.toLowerCase().includes(version.toLowerCase()))title+=" "+(version.toLowerCase().startsWith("v")?version:"v"+version);
    const row=node("div","dk-mocha-row"),left=node("div","dk-mocha-row-main");
    left.append(svg(index===0?doc:index===1?update:dlc),node("span","",title));
    const meta=[known(p.size),known(info.firmware)? "FW "+info.firmware:""].filter(Boolean).join(" · ");
    row.append(left);if(meta)row.append(node("span","dk-mocha-meta",meta));section.append(row);
   }
  }
  panel.append(section);
 }
 root.append(panel);
}
function dkDubLabel(v){return v===true?"Dublagem PT-BR confirmada":v===false?"Sem dublagem PT-BR":"Dublagem PT-BR não informada"}
function dkDubIndicator(v){const state=v===true?"yes":v===false?"no":"unknown";const n=node("span","dk-cusa-dub dk-dub-"+state,"PT-BR "+(v===true?"✓":v===false?"✕":"?"));n.title=dkDubLabel(v);n.setAttribute("aria-label",dkDubLabel(v));return n}

const dkLanguageNames=[["pt-br","Português brasileiro","Português (Brasil)","Português do Brasil","Brazilian Portuguese","Portuguese (Brazil)","Portuguese - Brazil","Portuguese Brazilian","Português BR"],["pt-pt","Português de Portugal","Português (Portugal)","Portuguese (Portugal)","European Portuguese","Português europeu"],["pt","Português (variante não informada)","Português","Portuguese"],["en","Inglês","English"],["en-us","Inglês americano","English (United States)","English (US)"],["en-gb","Inglês britânico","English (United Kingdom)","English (UK)"],["es","Espanhol","Spanish","Castelhano","Español"],["es-es","Espanhol da Espanha","Spanish (Spain)","Espanhol (Espanha)","Castilian Spanish"],["es-419","Espanhol latino-americano","Spanish (Latin America)","Latin American Spanish","Espanhol (América Latina)"],["es-mx","Espanhol mexicano","Spanish (Mexico)"],["fr","Francês","French","Français"],["fr-ca","Francês canadense","French (Canada)"],["de","Alemão","German","Deutsch"],["it","Italiano","Italian"],["ja","Japonês","Japanese"],["ko","Coreano","Korean"],["zh","Chinês","Chinese"],["zh-hans","Chinês simplificado","Simplified Chinese","Chinese (Simplified)"],["zh-hant","Chinês tradicional","Traditional Chinese","Chinese (Traditional)"],["ru","Russo","Russian"],["pl","Polonês","Polish"],["nl","Holandês","Dutch","Neerlandês"],["tr","Turco","Turkish"],["ar","Árabe","Arabic"],["cs","Tcheco","Czech","Checo"],["hu","Húngaro","Hungarian"],["sv","Sueco","Swedish"],["no","Norueguês","Norwegian"],["da","Dinamarquês","Danish"],["fi","Finlandês","Finnish"],["uk","Ucraniano","Ukrainian"],["el","Grego","Greek"],["th","Tailandês","Thai"],["id","Indonésio","Indonesian"],["vi","Vietnamita","Vietnamese"],["ro","Romeno","Romanian"],["he","Hebraico","Hebrew"],["hi","Hindi"],["bg","Búlgaro","Bulgarian"],["hr","Croata","Croatian"],["sk","Eslovaco","Slovak"],["sl","Esloveno","Slovenian"],["ms","Malaio","Malay"],["ca","Catalão","Catalan"]];
function dkLanguageKey(v){return String(v||"").normalize("NFD").replace(/[\u0300-\u036f]/g,"").toLowerCase().replace(/[^a-z0-9]+/g," ").trim()}
function dkLanguageCode(v){
 const original=String(v||"").trim().replace(/\s+/g," ");if(!original)return "";
 const key=dkLanguageKey(original);
 const match=dkLanguageNames.find(row=>row.some(name=>dkLanguageKey(name)===key));
 if(match)return match[0];
 return /^[a-z]{2,3}(?:[-_][a-z0-9]{2,8})*$/i.test(original)?original.toLowerCase().replace(/_/g,"-"):original;
}
function dkLanguageName(v){
 const code=dkLanguageCode(v),row=dkLanguageNames.find(x=>x[0]===code);
 if(row)return row[1];
 if(/^[a-z]{2,3}(?:-[a-z0-9]{2,8})*$/.test(code)){try{const name=new Intl.DisplayNames(["pt-BR"],{type:"language",fallback:"none"}).of(code);if(name)return name.charAt(0).toUpperCase()+name.slice(1)}catch(e){}}
 return code;
}
function dkLanguageUnique(values){
 const seen=new Set(),out=[];
 for(const v of values){const code=dkLanguageCode(v),key=dkLanguageKey(code);if(key&&!seen.has(key)){seen.add(key);out.push(code)}}
 return out;
}
const dkLanguageMap={
 "pt-br":["🇧🇷","Português brasileiro"],"pt-pt":["🇵🇹","Português de Portugal"],"pt":["🇵🇹","Português (variante não informada)"],
 "en":["🇺🇸","Inglês"],"en-us":["🇺🇸","Inglês americano"],"en-gb":["🇬🇧","Inglês britânico"],
 "es":["🇪🇸","Espanhol"],"es-es":["🇪🇸","Espanhol da Espanha"],"es-419":["🌎","Espanhol latino-americano"],"es-mx":["🇲🇽","Espanhol mexicano"],
 "fr":["🇫🇷","Francês"],"fr-ca":["🇨🇦","Francês canadense"],"de":["🇩🇪","Alemão"],"it":["🇮🇹","Italiano"],
 "ja":["🇯🇵","Japonês"],"ko":["🇰🇷","Coreano"],"zh":["🇨🇳","Chinês"],"zh-hans":["🇨🇳","Chinês simplificado"],"zh-hant":["🇹🇼","Chinês tradicional"],
 "ru":["🇷🇺","Russo"],"pl":["🇵🇱","Polonês"],"nl":["🇳🇱","Holandês"],"tr":["🇹🇷","Turco"],"ar":["🌐","Árabe"],"cs":["🇨🇿","Tcheco"],"hu":["🇭🇺","Húngaro"],
 "sv":["🇸🇪","Sueco"],"no":["🇳🇴","Norueguês"],"da":["🇩🇰","Dinamarquês"],"fi":["🇫🇮","Finlandês"],"uk":["🇺🇦","Ucraniano"],"el":["🇬🇷","Grego"],"th":["🇹🇭","Tailandês"],"id":["🇮🇩","Indonésio"],"vi":["🇻🇳","Vietnamita"],"ro":["🇷🇴","Romeno"]
};
function dkLanguageList(pkg,index,key,ptKey){
 const source=edition||game;
 const explicit=index===0&&Array.isArray(source[key])?source[key]:(Array.isArray(pkg[key])?pkg[key]:null);
 const pt=index===0?source[ptKey]:(typeof pkg[ptKey]==="boolean"?pkg[ptKey]:null);
 const codes=new Set(dkLanguageUnique((explicit||[]).filter(v=>typeof v==="string")));
 if(pt===true)codes.add("pt-br");else if(pt===false)codes.delete("pt-br");
 return {codes:[...codes],known:explicit!==null,partial:explicit===null&&codes.size>0};
}
function dkCloseLanguageHint(){document.querySelectorAll(".dk-language-hint").forEach(n=>n.remove());document.querySelectorAll(".dk-language-flag[aria-expanded=true]").forEach(n=>n.setAttribute("aria-expanded","false"))}
document.addEventListener("click",e=>{if(!e.target.closest(".dk-language-flag,.dk-language-hint"))dkCloseLanguageHint()});
function dkLanguageLine(meta,pkg,index,label,key,ptKey,icon){
 const data=dkLanguageList(pkg,index,key,ptKey);
 const names=[...new Set(data.codes.filter(code=>code!=="pt-br").map(dkLanguageName).filter(Boolean))];
 if(!names.length)return;
 const line=node("div","dk-package-line dk-language-line dk-language-full"),values=node("div","dk-language-values"),heading=node("div","dk-language-heading");
 heading.append(svg(icon),node("span","",label));line.append(heading,values);
 let expanded=false;
 const paint=()=>{
  values.replaceChildren();
  for(const name of (expanded?names:names.slice(0,3)))values.append(node("span","dk-language-name",name));
  if(names.length>3){const toggle=node("button","dk-language-more",expanded?"Ver menos":"Ver todos ("+names.length+")");toggle.type="button";toggle.setAttribute("aria-expanded",String(expanded));toggle.onclick=()=>{expanded=!expanded;paint();values.querySelector(".dk-language-more")?.focus({preventScroll:true})};values.append(toggle)}
 };
 paint();meta.append(line);
}
function dkPackageMetadata(p,index,e,primaryVersion,single){
 const known=v=>{const t=String(v??"").trim();return /^(?:não informado|nao informado|n\/a|—|-|unknown)$/i.test(t)?"":t};
 const isFirmware=v=>/^\d+\.\d+\+$/.test(v);
 const rawVersion=known(p.version),ownFirmware=known(p.firmware)||(isFirmware(rawVersion)?rawVersion:"");
 const refVersion=single?(index===0?(known(e?.baseVersion)||known(primaryVersion)):index===1?known(e?.updateVersion):""):"";
 const version=rawVersion&&!isFirmware(rawVersion)&&rawVersion!==ownFirmware?rawVersion:refVersion&&!isFirmware(refVersion)&&refVersion!==ownFirmware?refVersion:"";
 const referenceFirmware=index!==2?known(e?.firmware):"";
 return {version,firmware:ownFirmware||referenceFirmware,firmwareFromEdition:!ownFirmware&&!!referenceFirmware};
}
let dkActivePackageTab=0;
function dkMissingInfo(value){const v=String(value??"").trim();return !v||/^(?:não informado|nao informado|não informada|nao informada|n\/a|—|-|unknown|\?)$/i.test(v)}
const dkCompactDetailStyle=document.createElement("style");
dkCompactDetailStyle.id="dkCompactDetailInfo";
dkCompactDetailStyle.textContent=`
#gameDetails#gameDetails #decksEditions .dk-choices button{min-height:46px!important;padding:6px 3px!important}
#gameDetails#gameDetails #decksEditions .dk-choices small{margin-top:2px!important}
#gameDetails#gameDetails #packageTabs{margin-top:13px!important}
#gameDetails#gameDetails #packageTabs button{min-height:44px!important;padding:5px 3px!important}
#gameDetails#gameDetails #gamePackages h3{margin:14px 0 7px!important}
#gameDetails#gameDetails #gamePackages .dk-server-grid{gap:6px!important}
#gameDetails#gameDetails #gamePackages .dk-server{min-height:31px!important;padding:6px 4px!important;flex-direction:row!important;gap:5px!important;font-size:11px!important;border-radius:8px!important;background:linear-gradient(145deg,color-mix(in srgb,var(--accent) 65%,#242424),color-mix(in srgb,var(--accent) 35%,#080808))!important;border:1px solid color-mix(in srgb,var(--accent) 55%,#454545)!important;box-shadow:inset 0 1px 0 #ffffff12,0 2px 4px #0005!important;cursor:default!important;opacity:1!important}
#gameDetails#gameDetails #gamePackages .dk-server .dk-icon{width:14px!important;height:14px!important;flex:none!important}
#gameDetails#gameDetails #gamePackages .dk-server span{min-width:0;overflow-wrap:anywhere}
#gameDetails#gameDetails #gamePackages button.full.red{margin-top:16px!important}
#gameDetails .dk-compat-dot{font-size:11px!important;flex:none;line-height:1}
#gameDetails .dk-compat-compatible{color:#4ade80!important}
#gameDetails .dk-compat-unknown{color:#facc15!important}
#gameDetails .dk-compat-incompatible{color:#f87171!important}
#gameDetails .dk-compat-line{display:flex!important;align-items:center;justify-content:center;gap:6px;font-size:inherit!important;font-weight:inherit;white-space:normal;text-align:center}
#gameDetails .dk-compat-note{font-size:11px;line-height:1.5;color:#c1c1c1;margin-top:8px;display:block}
#gameDetails #packageTabs.dk-simple-ps4{display:none!important}
#gameDetails #gamePackages.dk-simple-ps4{margin-top:0!important}
#gameDetails #gamePackages.dk-simple-ps4 button.full.red{margin-top:12px!important}
#gameDetails #decksEditions .dk-cusa-dub{display:block;font-size:10px!important;font-weight:600;line-height:1.3;margin-top:4px}
#gameDetails #decksEditions .dk-dub-yes{color:#4ade80!important}
#gameDetails #decksEditions .dk-dub-no{color:#f87171!important}
#gameDetails #decksEditions .dk-dub-unknown{color:#b8b8bd!important}
#gameDetails#gameDetails #decksEditions .dk-mocha-panel{background:rgba(15,15,18,var(--dk-panel-opacity,.75))!important;border:1px solid #ffffff20!important;border-radius:12px;padding:5px 14px;box-shadow:0 3px 0 #07070980,0 7px 13px #0005;backdrop-filter:blur(3px);-webkit-backdrop-filter:blur(3px);color:#f4f4f5;text-align:left}
#gameDetails #decksEditions .dk-mocha-section+.dk-mocha-section{border-top:1px solid #ffffff3b}
#gameDetails #decksEditions .dk-mocha-header{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:10px 0;font-size:14px}
#gameDetails #decksEditions .dk-mocha-region{font-size:12px;font-weight:400;color:#d2d2d7}
#gameDetails #decksEditions .dk-mocha-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 0;border-top:1px solid #ffffff1e;font-size:12px;line-height:1.35}
#gameDetails #decksEditions .dk-mocha-row-main{display:flex;align-items:center;gap:10px;min-width:0;flex:1;overflow-wrap:anywhere}
#gameDetails #decksEditions .dk-mocha-row-main .dk-icon{width:17px;height:17px;flex:none;color:#ddd}
#gameDetails #decksEditions .dk-mocha-meta{font-size:10px;max-width:43%;text-align:right;flex:none;color:#d0d0d4;overflow-wrap:anywhere}
#gameDetails #decksEditions .dk-mocha-variant{font-size:11px;color:#d0d0d4;padding:5px 0}
#gameDetails #decksEditions .dk-mocha-empty{font-size:12px;padding:12px 14px;color:#d0d0d4}
`;
document.head.append(dkCompactDetailStyle);
// Group matching package variants for display only; never merge distinct files from the same host.
function dkGroupServerOptions(items,index){
 const buckets=new Map(),groups=[];
 const normalize=v=>String(v??"").trim().toLowerCase().replace(/\s+/g," ");
 const languages=v=>Array.isArray(v)?[...new Set(v.map(normalize))].sort():null;
 const hostRank={Mocha:0,MediaFire:1,"1Fichier":2};
 for(const p of items){
  const host=dkServerName(p),label=normalize(p.name),version=normalize(p.version),firmware=normalize(p.firmware);
  // A generic DLC name is not sufficient to identify the same add-on.
  const ambiguous=index===2&&(!label||/^(?:dlc(?:s)?|conteúdo adicional|add-?on)(?:\s*\(?\d+\)?)?$/.test(label));
  if(!host||ambiguous){groups.push([p]);continue;}
  const key=JSON.stringify([normalize(p.cusa),label,version,firmware,normalize(p.size),normalize(p.archiveFormat||"pkg"),normalize(p.variant),normalize(p.contentId||p.content_id),normalize(p.packageId||p.package_id),p.dubPtBr??null,p.subPtBr??null,p.interfacePtBr??null,languages(p.audioLanguages),languages(p.subtitleLanguages)]);
  if(!buckets.has(key)){const bucket=[];buckets.set(key,bucket);groups.push(bucket);}
  buckets.get(key).push(p);
 }
 return groups.flatMap(bucket=>{
  const hosts=bucket.map(p=>normalize(dkServerName(p)));
  if(new Set(hosts).size!==hosts.length)return bucket.map(p=>[p]);
  return [bucket.slice().sort((a,b)=>(hostRank[dkServerName(a)]??9)-(hostRank[dkServerName(b)]??9))];
 });
}
function draw(index){dkActivePackageTab=index;dkCloseLanguageHint();rows();let tabs=el("packageTabs"),root=el("gamePackages");tabs.replaceChildren();root.replaceChildren();const simple=dkSimplePs4(game);tabs.classList.toggle("dk-simple-ps4",simple);root.classList.toggle("dk-simple-ps4",simple);if(simple){dkDrawSourceAction(root);return}let keys=["base","updates","dlcs"];["Game Base","Update","DLC"].forEach((t,i)=>{let b=node("button",i===index?"selected":"",t);b.setAttribute("aria-pressed",String(i===index));b.onclick=()=>draw(i);tabs.append(b)});let items=packages(keys[index]);if(!items.length)root.append(node("div","package-empty","Nenhuma informação cadastrada para esta edição."));const groups=dkGroupServerOptions(items,index);groups.forEach(options=>{let p=options[0];let card=node("div","package-card");const label=String(p.name||"").trim();const generic=/^(?:game\s*base|jogo\s*base|base\s*game|base|update(?:s)?|atualizaç(?:ão|ões)|dlc(?:s)?)$/i.test(label);if(label&&!generic&&label!==(game.name||game.title||"")&&groups.length>1)card.append(node("strong","dk-package-name",label));let meta=node("div","package-meta dk-package-meta");function field(icon,label,value){if(dkMissingInfo(value))return;let line=node("div","dk-package-line");line.append(svg(icon),node("span","",label),node("b","",String(value)));meta.append(line)}const info=dkPackageMetadata(p,index,edition||game,(!edition||edition.cusa===norm(game.cusa))?game.version:"",groups.length===1),displayVersion=info.version;if(index!==2&&displayVersion)field('<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8 9h8M8 14h6"/>',"Versão",displayVersion);if(index!==2)field('<rect x="6" y="6" width="12" height="12" rx="2"/><path d="M9 2v4m6-4v4M9 18v4m6-4v4M2 9h4m-4 6h4m12-6h4m-4 6h4"/>',info.firmwareFromEdition?"Firmware do CUSA":"Firmware",info.firmware);field(paths.size,"Tamanho",p.size);if(meta.children.length)card.append(meta);if(meta.children.length||card.children.length)root.append(card);
 const names=[...new Set(options.map(dkServerName).filter(name=>!dkMissingInfo(name)))];
 if(names.length){
  const h=node("h3","","Servidores cadastrados"),grid=node("div","dk-server-grid");
  for(const name of names){
   const server=node("div","dk-server");
   const v=dkCompatSummary(options.filter(p=>dkServerName(p)===name));
   server.append(dkCompatDot(v),node("span","",name));server.title=dkCompatLabel(v);server.setAttribute("aria-label",name+" — "+dkCompatLabel(v));
   grid.append(server);
  }
  root.append(h,grid);
 }
 });
 if(groups.length) {const note=node("small","dk-compat-note");note.append(dkCompatDot("compatible"),document.createTextNode(" Compatível · "),dkCompatDot("unknown"),document.createTextNode(" Não confirmado · "),dkCompatDot("incompatible"),document.createTextNode(" Incompatível nos testes. A disponibilidade real pode mudar."));root.append(note)}
 dkDrawSourceAction(root);
}
function dkDrawSourceAction(root){
 const action=node("button","full red","Acessar downloads");
 action.type="button";
 let source="";
 try{const u=new URL(String(game.sourcePage||"").trim());if(u.protocol==="https:"&&!u.username&&!u.password&&!u.port)source=u.href}catch(e){}
 action.disabled=!source;
 action.onclick=()=>{if(!source)return;if(!connected){alert("Conecte seu PS4 primeiro.");showPage("console");return}if(audio)audio.pause();try{PlayZone.openHosting(source)}catch(e){alert("Não foi possível abrir a página de origem.")}};
 root.append(action);
 if(!source)root.append(node("div","package-empty","Página de origem ainda não cadastrada."));
}
function carousel(root,items,per,render){let track=node("div","dk-track"),dots=node("div","dk-dots");for(let i=0;i<items.length;i+=per){let page=node("div","dk-media-page");page.style.gridTemplateColumns="repeat("+per+",minmax(0,1fr))";items.slice(i,i+per).forEach(x=>page.append(render(x)));track.append(page);let b=node("button",i===0?"active":"");b.setAttribute("aria-label","Página "+(i/per+1));b.onclick=()=>track.scrollTo({left:page.offsetLeft-track.offsetLeft,behavior:"smooth"});dots.append(b)}track.onscroll=()=>Array.from(dots.children).forEach((b,i)=>b.classList.toggle("active",i===Math.round(track.scrollLeft/Math.max(1,track.clientWidth))));root.append(track);if(track.children.length>1)root.append(dots)}
function media(){
 const root=el("dkMedia");root.replaceChildren();
 document.getElementById("pz-gallery")?.remove();
 const desc=typeof game.description==="string"?game.description.trim():"";
 if(desc){
  const d=node("details","dk-about"),s=node("summary","dk-about-summary");
  s.append(svg('<path d="M6 3h8l4 4v14H6zM14 3v5h4M9 12h6M9 16h6"/>'),node("span","","Descrição"),svg('<path d="m6 9 6 6 6-6"/>',"dk-about-chevron"));
  d.append(s,node("p","",desc));root.append(d);
 }
 const raw=Array.isArray(game.screenshots)?game.screenshots:typeof game.screenshots==="string"?game.screenshots.split(/\r?\n/):[];
 const shots=[...new Set(raw.filter(v=>typeof v==="string").map(v=>url(v.trim())).filter(Boolean))].slice(0,10);
 if(shots.length){
  root.append(node("h3","dk-shots-heading","Capturas de tela"));
  carousel(root,shots,2,u=>{
   const b=node("button","dk-shot"),im=node("img");b.type="button";b.setAttribute("aria-label","Ampliar captura de tela");im.src=u;im.alt="Captura de tela";im.loading="lazy";b.append(im);
   b.onclick=()=>{const o=node("div","dk-overlay"),large=node("img"),x=node("button","","Fechar");large.src=u;large.alt=im.alt;x.onclick=()=>o.remove();o.onclick=e=>{if(e.target===o)o.remove()};o.append(large,x);document.body.append(o)};
   return b;
  });
 }
}
function dkRenderEditionChoices(){let root=el("decksEditions");root.replaceChildren();if(dkSimplePs4(game)){root.append(node("h3","","Informações"));dkRenderMochaInfo(root);return}if(editions.length){root.append(node("h3","","Informações"));let grid=node("div","dk-choices");editions.forEach(e=>{let b=node("button",e===edition?"selected":"");const v=dkCompatSummary(dkEditionPackages(game,"base",e));const region=dkRegion(e.region,true)+(e.variant?" · "+e.variant:"");if(dkSimplePs4(game)){b.append(document.createTextNode(e.cusa),node("small","",region),dkDubIndicator(e.dubPtBr));b.setAttribute("aria-label",e.cusa+" — "+region+" — "+dkDubLabel(e.dubPtBr))}else{b.append(dkCompatLine(v,e.cusa),node("small","",region));b.setAttribute("aria-label",e.cusa+" — "+region+" — "+dkCompatLabel(v))}b.setAttribute("aria-pressed",String(e===edition));b.onclick=()=>{edition=e;Array.from(grid.children).forEach(x=>{x.classList.toggle("selected",x===b);x.setAttribute("aria-pressed",String(x===b))});draw(dkActivePackageTab)};grid.append(b)});root.append(grid)}}
openGame=function(g){stop();game=g;editions=dkVisibleEditions(g);edition=editions[0]||null;open(g);let detail=el("gameDetails"),accent=g.theme&&g.theme.accent;detail.style.setProperty("--accent",/^#[0-9a-f]{6}$/i.test(accent||"")?accent:"#888888");let bg=url(g.theme&&g.theme.background)||url(g.background)||url(g.cover);el("detailBackground").style.backgroundImage=bg?'url('+JSON.stringify(bg)+')':"none";el("detailCategory").textContent=g.category||"";detail.querySelector(".platform-tag").textContent=g.platform||"PS4";dkRenderEditionChoices();let sound=el("dkSound"),music=url(g.musicUrl);sound.hidden=!music;sound.replaceChildren(svg(paths.mute));sound.setAttribute("aria-pressed","false");sound.onclick=()=>{if(!music)return;if(!audio){audio=new Audio(music);audio.loop=true;audio.volume=Math.max(0,Math.min(1,Number(g.theme?.volume??15)/100))}if(audio.paused){audio.play().then(()=>{localStorage.setItem("dkThemeAudio","on");sound.setAttribute("aria-pressed","true");sound.replaceChildren(svg(paths.sound))}).catch(()=>{})}else{audio.pause();localStorage.setItem("dkThemeAudio","off");sound.setAttribute("aria-pressed","false");sound.replaceChildren(svg(paths.mute))}};if(music&&localStorage.getItem("dkThemeAudio")!=="off")sound.click();draw(0);media()};
function dkDetailVisualSignature(g){return JSON.stringify([g.name,g.title,g.platform,g.category,g.categories,g.cover,g.homeCover,g.catalogCover,g.detailCover,g.titleLogo,g.logoTransform,g.background,g.theme,g.musicUrl])}
window.dkRefreshOpenEdition=function(){
 const detail=el("gameDetails");
 if(!game||!detail.classList.contains("visible"))return;
 const fresh=games.find(g=>String(g.id)===String(game.id));
 if(!fresh){closeGame();return}
 if(JSON.stringify(game)===JSON.stringify(fresh))return;
 const code=edition?.cusa,variant=dkVariantKey(edition?.variant),tab=dkActivePackageTab,scroll=detail.scrollTop,pageY=window.scrollY,aboutOpen=!!detail.querySelector(".dk-about[open]");
 const visualChanged=dkDetailVisualSignature(game)!==dkDetailVisualSignature(fresh);
 const oldMedia=JSON.stringify([game.screenshots,game.description,game.trailer,game.trailers,game.gameplay]);
 if(visualChanged){
  openGame(fresh);
 }else{
  game=fresh;editions=dkVisibleEditions(fresh);
 }
 edition=editions.find(e=>e.cusa===code&&dkVariantKey(e.variant)===variant)||editions[0]||null;
 dkRenderEditionChoices();draw(tab);
 if(!visualChanged&&oldMedia!==JSON.stringify([game.screenshots,game.description,game.trailer,game.trailers,game.gameplay]))media();
 if(aboutOpen){const about=detail.querySelector(".dk-about");if(about)about.open=true}
 detail.scrollTop=scroll;window.scrollTo(0,pageY);
};
closeGame=function(){stop();document.querySelectorAll(".dk-overlay").forEach(n=>n.remove());close()};
window.addEventListener("dkAudioSettings",()=>{if(localStorage.getItem("dkThemeAudio")==="off"){if(audio)audio.pause();return}if(document.getElementById("gameDetails").classList.contains("visible")&&game&&url(game.musicUrl)&&(!audio||audio.paused))document.getElementById("dkSound").click()});
document.addEventListener("visibilitychange",()=>{if(document.hidden&&audio){audio.pause();el("dkSound").replaceChildren(svg(paths.mute))}});
})();

/* Independent detail artwork and adjustable title */
(function(){
const previous=openGame;
const style=document.createElement("style");style.textContent=`
#gameDetails .dk-art-layout{display:grid!important;grid-template-columns:43% minmax(0,1fr)!important;gap:10px!important;align-items:end!important}
#gameDetails .dk-art-left,#gameDetails .dk-art-right{min-width:0;display:flex;flex-direction:column;gap:5px}
#gameDetails .dk-art-left #detailCover{width:100%!important;height:auto!important;aspect-ratio:2/3;object-fit:cover}
#gameDetails .dk-art-right #detailLanguage{height:auto!important;min-height:140px;width:100%!important;box-sizing:border-box}
#gameDetails .dk-art-right #detailName{margin:0!important;min-height:38px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:19px;overflow:hidden}
#gameDetails .dk-art-right #detailName img{width:100%;height:48px;object-fit:contain;aspect-ratio:auto!important}
#gameDetails .dk-art-left .platform-tag{align-self:flex-start;margin:0!important;background:none!important;border:0!important;padding:0!important}
#gameDetails #detailCategory{display:none!important}
`;document.head.append(style);
function dkLogoFit(w,h,iw,ih,zoom,x,y){
 if(!(w>0&&h>0&&iw>0&&ih>0))return null;
 const limit=Math.min(w/iw,h/ih),scale=limit*Math.min(1,.9*zoom/100);
 const width=iw*scale,height=ih*scale;
 const dx=Math.max(-(w-width)/2,Math.min((w-width)/2,x)),dy=Math.max(-(h-height)/2,Math.min((h-height)/2,y));
 return {width,height,left:(w-width)/2+dx,top:(h-height)/2+dy};
}
const safe=v=>{try{const u=new URL(v);return u.protocol==="https:"?u.href:""}catch(e){return ""}};
const clamp=(v,d,a,b)=>Number.isFinite(Number(v))&&v!==undefined&&v!==null?Math.max(a,Math.min(b,Number(v))):d;
openGame=function(g){previous.apply(this,arguments);const root=el("gameDetails"),header=root.querySelector(".detail-header"),cover=el("detailCover"),title=el("detailName"),info=el("detailLanguage"),platform=root.querySelector(".platform-tag");if(!header.querySelector(".dk-art-left")){const l=document.createElement("div"),r=document.createElement("div");l.className="dk-art-left";r.className="dk-art-right";l.append(platform,cover);r.append(title,info);header.replaceChildren(l,r);header.classList.add("dk-art-layout")}const arts=dkArtwork(g,"detail");cover.style.display=arts.length?"block":"none";dkSetArtwork(cover,arts,()=>{cover.style.display="none";cover.removeAttribute("src")});const logo=safe(g.titleLogo),name=g.name||g.title||"";if(title.dkLogoObserver){title.dkLogoObserver.disconnect();title.dkLogoObserver=null}if(title.dkLogoResize){window.removeEventListener("resize",title.dkLogoResize);title.dkLogoResize=null}title.classList.remove("dk-title-has-logo");title.textContent=name;if(logo){const im=document.createElement("img");im.alt=name;im.className="dk-fitted-logo";const t=g.logoTransform||{};title.classList.add("dk-title-has-logo");title.replaceChildren(im);function layout(){if(im.parentNode!==title||!im.naturalWidth)return;const w=title.clientWidth-8,h=title.clientHeight-8;const rect=dkLogoFit(w,h,im.naturalWidth,im.naturalHeight,clamp(t.zoom,100,40,160),clamp(t.x,0,-30,30),clamp(t.y,0,-30,30));if(!rect)return;for(const [key,value] of Object.entries(rect))im.style.setProperty(key,(value+(key==="top"||key==="left"?4:0))+"px","important");im.style.visibility="visible"}im.style.visibility="hidden";im.onload=layout;im.onerror=()=>{if(im.parentNode!==title)return;if(title.dkLogoObserver)title.dkLogoObserver.disconnect();title.dkLogoObserver=null;if(title.dkLogoResize)window.removeEventListener("resize",title.dkLogoResize);title.dkLogoResize=null;title.classList.remove("dk-title-has-logo");title.textContent=name};if(window.ResizeObserver){title.dkLogoObserver=new ResizeObserver(layout);title.dkLogoObserver.observe(title)}else{title.dkLogoResize=layout;window.addEventListener("resize",layout)}im.src=logo;if(im.complete&&im.naturalWidth)layout()}};
})();

/* Full-screen dynamic theme */
(function(){
function dkDarkThemeColor(accent){
 const value=/^#[0-9a-f]{6}$/i.test(accent||"")?accent:"#888888";
 const rgb=[1,3,5].map(i=>Math.round(parseInt(value.slice(i,i+2),16)*.14+7));
 return "rgb("+rgb.join(",")+")";
}

const open=openGame,close=closeGame;let video=null;
const safe=v=>{try{const u=new URL(v);return u.protocol==="https:"?u.href:""}catch(e){return ""}};
const clamp=(v,d,a,b)=>Number.isFinite(Number(v))&&v!=null?Math.max(a,Math.min(b,Number(v))):d;
const css=document.createElement("style");css.textContent="#dkThemeVideo{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;pointer-events:none;visibility:hidden!important;opacity:0!important}#dkThemeVideo.dk-frame-ready{visibility:visible!important;opacity:1!important}#dkThemeVideo::-webkit-media-controls,#dkThemeVideo::-webkit-media-controls-start-playback-button,#dkThemeVideo::-webkit-media-controls-overlay-play-button{display:none!important;-webkit-appearance:none!important}#detailBackground.dk-video-loading{background-image:none!important;background-color:#080808!important}#dkThemeShade{position:absolute;inset:0;pointer-events:none}";document.head.append(css);
function stop(){el("detailBackground").classList.remove("dk-video-loading");if(video){const old=video;video=null;if(old.dkCleanup)old.dkCleanup();old.pause();old.removeAttribute("src");old.load();old.remove()}document.getElementById("dkThemeShade")?.remove()}
openGame=function(g){stop();open.apply(this,arguments);const t=g.theme||{},bg=el("detailBackground"),root=el("gameDetails");const darkness=clamp(t.darkness,35,0,85)/100,blur=clamp(t.blur,0,0,12),opacity=clamp(t.panelOpacity,75,20,100)/100,shadow=clamp(t.logoShadow,5,0,20);root.style.setProperty("--dk-theme-bottom",dkDarkThemeColor(root.style.getPropertyValue("--accent").trim()));root.style.setProperty("--dk-panel-opacity",String(opacity));const shade=document.createElement("div");shade.id="dkThemeShade";shade.style.background="rgba(0,0,0,"+darkness+")";const source=safe(t.videoUrl);if(source){
 const v=document.createElement("video");video=v;v.id="dkThemeVideo";v.muted=true;v.defaultMuted=true;v.loop=true;v.playsInline=true;v.setAttribute("playsinline","");v.setAttribute("webkit-playsinline","");v.setAttribute("muted","");v.controls=false;v.removeAttribute("controls");v.disablePictureInPicture=true;v.disableRemotePlayback=true;v.setAttribute("aria-hidden","true");v.tabIndex=-1;v.autoplay=localStorage.getItem("dkMotion")!=="off";v.preload="auto";v.style.filter="blur("+blur+"px)";
 let frameId=null,pending=false,loadingTimer=null;
 const current=()=>video===v&&v.isConnected;
 const clearLoading=()=>{clearTimeout(loadingTimer);if(current())bg.classList.remove("dk-video-loading")};
 const reveal=()=>{frameId=null;pending=false;if(!current()||v.paused||v.readyState<2||localStorage.getItem("dkMotion")==="off")return;v.classList.add("dk-frame-ready");clearLoading()};
 const waitFrame=()=>{if(!current()||v.paused||v.readyState<2||pending||v.classList.contains("dk-frame-ready"))return;pending=true;if(typeof v.requestVideoFrameCallback==="function"){frameId=v.requestVideoFrameCallback(reveal)}else{requestAnimationFrame(()=>requestAnimationFrame(reveal))}};
 const motionChanged=()=>{if(localStorage.getItem("dkMotion")==="off")clearLoading()};
 v.dkCleanup=()=>{clearTimeout(loadingTimer);window.removeEventListener("dkAudioSettings",motionChanged);if(frameId!==null&&typeof v.cancelVideoFrameCallback==="function")v.cancelVideoFrameCallback(frameId);frameId=null;pending=false};
 v.addEventListener("playing",waitFrame);v.addEventListener("timeupdate",waitFrame);
 v.onerror=()=>{if(!current())return;clearLoading();v.dkCleanup();video=null;v.remove()};
 bg.append(v);window.addEventListener("dkAudioSettings",motionChanged);
 if(v.autoplay){bg.classList.add("dk-video-loading");loadingTimer=setTimeout(clearLoading,8000)}
 v.src=source;if(v.autoplay)v.play().catch(clearLoading);
}bg.append(shade);el("detailName").style.filter=shadow?"drop-shadow(0 2px "+shadow+"px black)":"none";el("detailLanguage").style.setProperty("background","rgba(15,15,18,"+opacity+")","important");};
closeGame=function(){stop();close.apply(this,arguments)};
document.addEventListener("visibilitychange",()=>{if(video){if(document.hidden||localStorage.getItem("dkMotion")==="off")video.pause();else video.play().catch(()=>{})}});
})();

/* Decks detail polish */
(function(){
const style=document.createElement("style");style.textContent=`
#gameDetails .dk-art-right #detailName,#gameDetails .dk-art-right #detailName img{border:0!important;background:transparent!important;box-shadow:none!important;filter:none!important}
#gameDetails .dk-art-left .platform-tag{margin:0 0 12px!important;padding:5px 12px!important;border:1px solid var(--accent)!important;background:#101014bb!important;border-radius:9px!important;color:white!important;font-style:italic;letter-spacing:2px}
#gameDetails .dk-art-right #detailCategory{display:flex!important;align-self:flex-start;gap:5px;align-items:center;background:#101014bb;border:1px solid var(--accent);margin:0!important}
#gameDetails .dk-icon{color:#b8b8bd!important}
#gameDetails #detailLanguage,#gameDetails .dk-about,#gameDetails #detailCover{border-color:var(--accent)!important}
#gameDetails .detail-background{position:fixed!important;inset:0!important;height:100%!important;background-size:cover!important}
#gameDetails .detail-content{background:transparent!important}
`;document.head.append(style);
const old=openGame;
openGame=function(g){old.apply(this,arguments);const cat=el("detailCategory"),info=el("detailLanguage");el("detailName").after(cat);const genres=Array.isArray(g.categories)&&g.categories.length?g.categories:g.category;const labels=dkGenreLabels(genres);cat.replaceChildren(...labels.map(label=>{const chip=document.createElement("span");chip.className="dk-genre-chip";chip.textContent=label;return chip}));cat.hidden=!labels.length;cat.style.setProperty("visibility",labels.length?"visible":"hidden");const badge=el("gameDetails").querySelector(".platform-tag");if(badge&&String(g.platform||"PS4").toUpperCase()==="PS4"){const img=document.createElement("img");img.src="ps4-wordmark.svg";img.alt="PS4";img.onerror=()=>{badge.textContent="PS4"};badge.replaceChildren(img)}const clean=()=>{const row=info.firstElementChild;if(row&&row.textContent.includes("Categoria"))row.remove()};clean();if(!info.dkCategoryObserver){info.dkCategoryObserver=new MutationObserver(clean);info.dkCategoryObserver.observe(info,{childList:true})}};
})();

;(()=>{const style=document.createElement('style');style.textContent='#gameDetails #detailCategory{color:#fff!important}#gameDetails #detailLanguage .dk-icon{color:#b8b8bd!important}';document.head.append(style);})();

;(()=>{const style=document.createElement("style");style.id="dkUnifiedDetailPanels";style.textContent=`
#gameDetails .detail-header.dk-art-layout{align-items:stretch!important}
#gameDetails .detail-header.dk-art-layout .dk-art-left{align-self:start!important}
#gameDetails .detail-header.dk-art-layout .dk-art-right{align-self:stretch!important;justify-content:flex-end!important;gap:6px!important}
#gameDetails .dk-art-right #detailName{flex:1 0 auto;display:flex!important;align-items:center!important;justify-content:center!important;position:relative!important;width:100%!important;min-width:0!important;margin:0!important;text-align:center;overflow-wrap:anywhere}
#gameDetails .dk-art-right #detailName.dk-title-has-logo{min-height:clamp(72px,24vw,130px)!important;flex:1 0 0!important;overflow:hidden!important}
#gameDetails .dk-art-right #detailName .dk-fitted-logo{position:absolute!important;display:block!important;min-width:0!important;min-height:0!important;max-width:100%!important;max-height:100%!important;aspect-ratio:auto!important;object-fit:contain!important;transform:none!important;margin:0!important;padding:0!important;border:0!important;border-radius:0!important;background:transparent!important;box-shadow:none!important}
#gameDetails .dk-art-right #detailCategory{display:flex!important;flex-wrap:wrap!important;align-items:center!important;justify-content:flex-start!important;align-self:flex-start!important;gap:5px!important;width:auto!important;max-width:100%!important;min-width:0!important;padding:0!important;margin:0!important;background:none!important;border:0!important;box-shadow:none!important}
#gameDetails .dk-art-right #detailCategory[hidden]{display:none!important}
#gameDetails .dk-art-right #detailCategory .dk-genre-chip{display:inline-flex;align-items:center;max-width:100%;width:max-content;flex:0 1 auto;white-space:normal;overflow-wrap:anywhere;background:rgba(15,15,18,var(--dk-panel-opacity,.75))!important;color:#f2f2f4!important;border:0!important;border-radius:7px;padding:4px 8px;font-size:clamp(10px,2.9vw,12px);font-weight:500;line-height:1.2;box-shadow:0 2px 0 #07070980,inset 0 1px 0 #ffffff10}
#gameDetails .dk-art-right #detailLanguage{flex:0 0 auto!important}
#gameDetails .dk-art-right #detailLanguage,#gameDetails #gamePackages .package-card,#gameDetails #dkMedia .dk-about{background:rgba(15,15,18,var(--dk-panel-opacity,.75))!important;border:0!important;border-radius:12px!important;box-shadow:0 3px 0 #070709a6,0 7px 13px #0006,inset 0 1px 0 #ffffff10!important}
#gameDetails #gamePackages .package-card{padding:10px 12px!important}
#gameDetails #gamePackages .dk-package-meta .dk-package-line{border:0!important;border-top:0!important;padding:6px 0!important}
`;document.head.append(style)})();

(function(){const style=document.createElement("style");style.id="dkHomebrewUniform";style.textContent=`#catalog:has(#homebrewSections:not([hidden])) .catalog-tools{display:none!important}#catalog #homebrewSections .hb-heading{font-size:18px!important;font-weight:700!important;line-height:1.25!important;color:#f5f5f5!important;border-left:3px solid #c7a64d!important;padding-left:9px!important;margin:0 0 10px!important}#catalog #homebrewSections .hb-section{padding:8px 0 12px!important;margin:0!important;min-width:0!important;width:100%!important}#catalog #homebrewSections .hb-track{display:flex!important;width:100%!important;min-width:0!important;overflow-x:auto!important;scroll-snap-type:x mandatory!important}#catalog #homebrewSections .hb-page{flex:0 0 100%!important;min-width:0!important;display:grid!important;grid-template-columns:repeat(3,minmax(0,1fr))!important;gap:9px!important;scroll-snap-align:start}#catalog #homebrewSections .hb-card{min-width:0!important;width:100%!important}#catalog #homebrewSections .hb-empty{font-size:13px!important;padding:12px 0!important}#catalog #homebrewSections .hb-dots[hidden]{display:none!important}`;document.head.append(style);})();

;(()=>{const style=document.createElement("style");style.id="dkHomebrewCoverFlow";style.textContent=`
#catalog #homebrewSections .hb-track.hb-flow{position:relative!important;display:block!important;height:clamp(138px,43vw,206px)!important;min-height:138px!important;overflow:hidden!important;scroll-snap-type:none!important;perspective:650px;touch-action:pan-y;user-select:none}
#catalog #homebrewSections .hb-flow-card{position:absolute!important;left:50%;top:50%;width:clamp(114px,42%,180px)!important;aspect-ratio:1!important;padding:0!important;border:1px solid #ffffff29!important;border-radius:12px!important;background:#111!important;box-shadow:0 5px 14px #0008!important;transform:translate(-50%,-50%) translateX(calc(var(--hb-x) + var(--hb-drag,0%))) rotateY(var(--hb-r)) scale(var(--hb-scale));transition:transform .28s cubic-bezier(.22,.8,.28,1),opacity .28s,border-color .28s;overflow:hidden}
#catalog #homebrewSections .hb-flow-card,#catalog #homebrewSections .hb-flow-card.active{border:0!important;outline:0;box-shadow:0 5px 16px #0005!important;background:transparent!important}\n#catalog #homebrewSections .hb-flow-card:focus-visible{outline:2px solid #aaa;outline-offset:2px}\n#catalog #homebrewSections .hb-track.hb-dragging .hb-flow-card{transition:none!important}\n#catalog #homebrewSections .hb-selected-by{text-align:center;font-size:12px;color:#929292;margin:0 0 7px}\n#catalog #homebrewSections .hb-heading{border:0!important;padding-left:0!important}
#catalog #homebrewSections .hb-flow-card .hb-icon{height:100%;width:100%;border-radius:inherit}
#catalog #homebrewSections .hb-selected-name{text-align:center;font-size:14px;font-weight:650;margin:0 0 5px;color:#eee}
#catalog #homebrewSections .hb-dots{display:flex;flex-wrap:wrap;justify-content:center;gap:5px;margin:8px 0 12px}
#catalog #homebrewSections .hb-dots button{width:7px!important;height:7px!important;min-height:0!important;min-width:0!important;border:0!important;border-radius:9px!important;background:#555!important;padding:0!important;box-shadow:none!important}
#catalog #homebrewSections .hb-dots button.active{width:16px!important;background:#d4af37!important}
@media(prefers-reduced-motion:reduce){#catalog #homebrewSections .hb-flow-card{transition:none!important}}
#dkToolDetail{position:relative;isolation:isolate;background:#101010!important}\n#dkToolDetail .dk-tool-ambient{position:absolute;inset:0 0 auto;height:390px;overflow:hidden;z-index:-1;pointer-events:none;background:#15151b;mask-image:linear-gradient(#000 15%,transparent 100%);-webkit-mask-image:linear-gradient(#000 15%,transparent 100%)}\n#dkToolDetail .dk-tool-ambient img{width:100%;height:100%;object-fit:cover;filter:blur(65px) brightness(.45) saturate(1.25);transform:scale(1.4);opacity:.86}\n#dkToolDetail section{padding:16px 16px 115px;background:transparent!important;position:relative}\n#dkToolDetail .dk-tool-head{display:flex;align-items:center;gap:16px;margin:24px 0 26px}\n#dkToolDetail .dk-tool-icon{width:36%;max-width:150px;flex-shrink:0;aspect-ratio:1;border-radius:14px;background:#191919;border:0!important;box-shadow:0 8px 24px #0005;overflow:hidden;display:grid;place-items:center}
#dkToolDetail .dk-tool-icon img{width:100%;height:100%;object-fit:cover}
#dkToolDetail .dk-tool-copy{flex:1;min-width:0}
#dkToolDetail h2{overflow-wrap:anywhere;margin:0 0 8px;font-size:22px}
#dkToolDetail .dk-tool-type{color:#c8c8c8;font-size:12px}\n#dkToolDetail .dk-tool-by{color:#999;font-size:12px;margin:9px 0 0}\n#dkToolDetail .dk-tool-meta{display:flex;flex-wrap:wrap;gap:8px;margin:0 0 30px}\n#dkToolDetail .dk-tool-chip{display:inline-flex;align-items:center;gap:6px;font-size:12px;font-weight:600;background:#ffffff0d;border-radius:8px;padding:7px 11px;color:#ddd}\n#dkToolDetail .dk-tool-about{padding:0;margin:0 0 24px;background:transparent;border:0;box-shadow:none}\n#dkToolDetail .dk-tool-about h3{font-size:16px;margin:0 0 10px;color:#f4f4f4}\n#dkToolDetail .dk-tool-desc{white-space:pre-wrap;line-height:1.65;color:#c8c8c8;font-size:14px;margin:0}
#dkToolDetail .dk-tool-download{width:100%;margin:14px 0 8px;padding:14px;background:#161616!important;border:1px solid #a48b43!important;color:#d4b66b!important;border-radius:12px}
#dkToolDetail .dk-tool-download:disabled{opacity:.5}
#dkToolDetail{background:linear-gradient(180deg,rgba(var(--tool-rgb),.24),#101010 80%)!important}
#dkToolDetail .dk-tool-ambient{height:650px;background:rgba(var(--tool-rgb),.25);mask-image:linear-gradient(#000 28%,transparent 100%);-webkit-mask-image:linear-gradient(#000 28%,transparent 100%)}
#dkToolDetail .dk-tool-ambient img{filter:blur(48px) brightness(.82) saturate(1.45);opacity:.95}
#dkToolDetail .dk-tool-about,#dkToolDetail .dk-tool-actions{padding:18px;margin:0 0 16px;border:1px solid rgba(var(--tool-rgb),.26);border-radius:17px;background:linear-gradient(145deg,rgba(var(--tool-rgb),.13),#15151bd9 70%);box-shadow:0 9px 26px #0004;backdrop-filter:blur(12px)}
#dkToolDetail .dk-tool-meta{gap:9px;margin-bottom:23px}
#dkToolDetail .dk-tool-chip{display:flex;flex-direction:column;align-items:flex-start;justify-content:center;gap:4px;flex:1;min-width:0;padding:10px 12px;border:1px solid rgba(var(--tool-rgb),.65);background:linear-gradient(145deg,rgba(var(--tool-rgb),.35),#17171de8);box-shadow:0 3px 12px #0003;color:#fff;font-size:14px;font-weight:750}
#dkToolDetail .dk-tool-chip small{font-size:10px;color:#e2e2e2;font-weight:500;letter-spacing:.2px}
#dkToolDetail .dk-tool-by{color:#ddd;text-shadow:0 1px 4px #0008}
#dkToolDetail .dk-tool-ambient img{filter:blur(48px) brightness(.65) saturate(1.4)}
#dkToolDetail .dk-tool-download{margin:0 0 8px;background:linear-gradient(140deg,rgba(var(--tool-rgb),.38),rgba(var(--tool-rgb),.17))!important;border:1px solid rgba(var(--tool-rgb),.78)!important;color:#fff!important;box-shadow:0 5px 15px rgba(var(--tool-rgb),.13);font-weight:700}
#dkToolDetail .dk-tool-status{margin-bottom:0}
#dkToolDetail .dk-tool-github{display:inline-flex;align-items:center;gap:6px;margin:9px 0 0;padding:6px 9px;border:1px solid #ffffff25;border-radius:8px;background:#ffffff0b!important;color:#e3e3e3!important;font-size:11px;min-height:30px;width:auto;box-shadow:none;font-weight:500}
#dkToolDetail .dk-tool-github svg{width:15px;height:15px;fill:currentColor;flex:none}
#dkToolDetail .dk-tool-status{font-size:12px;color:#bcbcbc;line-height:1.5}
`;document.head.append(style);})();
;(()=>{const previous=openGame;const types=["Homebrews","Aplicativos","Emuladores"];const mk=(tag,cls,txt)=>{const n=document.createElement(tag);n.className=cls||"";if(txt)n.textContent=txt;return n};
let detail,request=0,colorRequest=0,shownKey="",shownGame=null,activeTool=null;const transferStates=new Map();
window.dkToolAccent=(id,rgb)=>{if(id===colorRequest&&detail&&/^\d{1,3},\d{1,3},\d{1,3}$/.test(rgb))detail.style.setProperty("--tool-rgb",rgb)};
function paintToolTransfer(){if(!detail)return;const b=detail.querySelector(".dk-tool-download"),c=detail.querySelector(".dk-tool-cancel"),t=detail.querySelector(".dk-tool-status"),wrap=detail.querySelector(".dk-tool-progress"),bar=wrap?.querySelector("i");if(!b||!c||!t||!wrap||!bar)return;const state=transferStates.get(shownKey),other=activeTool&&activeTool.key!==shownKey;b.disabled=!!other||!!state?.busy||b.dataset.valid!=="true";c.hidden=!state?.busy;wrap.hidden=!state||(!state.busy&&!state.success);wrap.classList.toggle("complete",!!state?.success);wrap.classList.toggle("indeterminate",!!state?.busy&&state.percent===null);const pct=state?.success?100:(state?.percent??0);bar.style.width=pct+"%";wrap.setAttribute("aria-valuenow",String(pct));if(state?.busy&&state.percent===null)wrap.removeAttribute("aria-valuenow");t.textContent=state?.message||(other?"Outro envio em andamento.":b.dataset.valid==="true"?"":"Arquivo PKG direto ainda não cadastrado.");t.hidden=!t.textContent;b.textContent=state?.success?"Baixar novamente":state?.busy?"Enviando…":"Baixar no PS4";}
window.dkToolInstallStatus=(id,message,busy)=>{if(!activeTool||id!==activeTool.id)return;const key=activeTool.key,success=!busy&&/^Transferência (?:de bytes )?concluída/i.test(message),match=String(message).match(/(\d{1,3})%/),percent=success?100:match?Math.min(100,Number(match[1])):null;transferStates.set(key,{message:success?"Transferência concluída ✓ — confira a instalação no PS4.":message,busy:!!busy,success,percent});if(!busy)activeTool=null;paintToolTransfer();if(success){catalogLastChecked=0;refreshOnlineCatalog(false);}};
window.dkRefreshOpenTool=()=>{if(!shownGame||!detail?.classList.contains("visible"))return;const fresh=games.find(x=>String(x.id)===String(shownGame.id));if(!fresh){if(!activeTool)showPage("catalog");return;}if(!activeTool&&JSON.stringify(fresh)!==JSON.stringify(shownGame)){const y=window.scrollY;openGame(fresh);window.scrollTo(0,y);}};
openGame=function(g){const type=platformCategory(g);if(!types.includes(type))return previous.apply(this,arguments);
if(!detail){detail=mk("div","page");detail.id="dkToolDetail";el("catalog").after(detail)}
shownGame=g;shownKey=String(g.id)+"|"+String(g.homebrewPkg?.url||"")+"|"+String(el("ip")?.value||"");detail.replaceChildren();const fallback={Homebrews:"90,140,245",Aplicativos:"30,190,155",Emuladores:"165,125,245"};const colorId=++colorRequest,manual=String(g.accentColor||"");const titleKey=String(g.name||g.title||"").toLowerCase();const known=/play\s*tube/.test(titleKey)?"235,35,70":/apollo/.test(titleKey)?"55,115,245":/xcloud|psbox/.test(titleKey)?"35,185,130":/avatar changer/.test(titleKey)?"90,105,245":"";const locked=/^#[0-9a-f]{6}$/i.test(manual);detail.style.setProperty("--tool-rgb",locked?[1,3,5].map(i=>parseInt(manual.slice(i,i+2),16)).join(","):known||fallback[type]);if(!locked&&g.cover&&typeof PlayZone!=="undefined"&&typeof PlayZone.resolveToolAccent==="function")PlayZone.resolveToolAccent(String(g.cover),colorId);const ambient=mk("div","dk-tool-ambient");ambient.setAttribute("aria-hidden","true");if(g.cover){const art=mk("img");art.alt="";art.src=g.cover;art.onerror=()=>art.remove();ambient.append(art)}detail.append(ambient);const section=mk("section"),back=mk("button","","‹ Voltar");back.type="button";back.onclick=()=>{if(window.dkHandleAndroidBack)window.dkHandleAndroidBack();else showPage("catalog")};back.classList.add("dk-tool-back");section.append(back);
const head=mk("div","dk-tool-head"),icon=mk("div","dk-tool-icon"),copy=mk("div","dk-tool-copy");if(g.cover){const img=mk("img");img.src=g.cover;img.alt=g.name||g.title;img.onerror=()=>{img.remove();icon.textContent="▣"};icon.append(img)}else icon.textContent="▣";
copy.append(mk("h2","",g.name||g.title),mk("div","dk-tool-type","PS4 • "+type));if(g.developer)copy.append(mk("p","dk-tool-by","by "+String(g.developer).replace(/^by\s+/i,"")));const github=String(g.developerGithub||"").trim();if(/^https:\/\/github\.com\/[A-Za-z0-9][A-Za-z0-9-]{0,38}\/?$/i.test(github)){const credit=mk("button","dk-tool-github");credit.type="button";credit.setAttribute("aria-label","Abrir perfil oficial do desenvolvedor no GitHub");credit.innerHTML='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 .75a11.25 11.25 0 0 0-3.56 21.92c.56.1.77-.24.77-.54v-2.1c-3.13.68-3.79-1.33-3.79-1.33-.51-1.3-1.25-1.65-1.25-1.65-1.02-.7.08-.68.08-.68 1.13.08 1.72 1.16 1.72 1.16 1 1.72 2.63 1.22 3.27.93.1-.72.4-1.22.71-1.5-2.5-.28-5.13-1.25-5.13-5.56 0-1.23.44-2.23 1.16-3.02-.12-.28-.5-1.43.11-2.98 0 0 .95-.3 3.1 1.15a10.78 10.78 0 0 1 5.64 0c2.15-1.46 3.1-1.15 3.1-1.15.61 1.55.23 2.7.11 2.98.72.79 1.16 1.79 1.16 3.02 0 4.32-2.64 5.28-5.15 5.56.41.35.77 1.03.77 2.08v3.08c0 .3.2.65.78.54A11.25 11.25 0 0 0 12 .75Z"/></svg><span>GitHub oficial</span>';credit.onclick=()=>PlayZone.openOfficialLink(github);copy.append(credit);}head.append(icon,copy);section.append(head);
if(g.cover&&!locked){const sample=new Image();sample.crossOrigin="anonymous";sample.onload=()=>{if(!detail.contains(head))return;try{const c=document.createElement("canvas");c.width=c.height=32;const ctx=c.getContext("2d");ctx.drawImage(sample,0,0,32,32);const d=ctx.getImageData(0,0,32,32).data,bins=Array.from({length:12},()=>({w:0,r:0,g:0,b:0}));for(let i=0;i<d.length;i+=4){const r=d[i],g=d[i+1],b=d[i+2],max=Math.max(r,g,b),min=Math.min(r,g,b),delta=max-min;if(d[i+3]<180||max<45||delta<28)continue;let h=max===r?(g-b)/delta:max===g?2+(b-r)/delta:4+(r-g)/delta;h=(h+6)%6;const bin=bins[Math.floor(h*2)%12],w=delta*delta;bin.w+=w;bin.r+=r*w;bin.g+=g*w;bin.b+=b*w;}const best=bins.sort((a,b)=>b.w-a.w)[0];if(best.w){const rgb=[best.r,best.g,best.b].map(v=>v/best.w);const peak=Math.max(...rgb);detail.style.setProperty("--tool-rgb",rgb.map(v=>Math.round(35+v/peak*195)).join(","));}}catch(e){/* Cross-origin images retain category fallback. */}};sample.src=g.cover;}
const p=g.homebrewPkg||null;const meta=mk("div","dk-tool-meta");const chip=(label,value)=>{const n=mk("div","dk-tool-chip");n.append(mk("small","",label),mk("strong","",value));meta.append(n)};chip("Formato","PKG");chip("Versão",p?.version||g.version?"v"+String(p?.version||g.version).replace(/^v/i,""):"—");chip("Tamanho",p?.sizeBytes?(p.sizeBytes>=1000000000?(p.sizeBytes/1000000000).toFixed(2)+" GB":(p.sizeBytes/1000000).toFixed(1)+" MB"):"—");section.append(meta);
const about=mk("div","dk-tool-about");about.append(mk("h3","","Sobre o aplicativo"),mk("p","dk-tool-desc",g.description||"Descrição ainda não cadastrada."));section.append(about);
const hosted=(Array.isArray(g.base)?g.base:[]).filter(p=>dkRemoteServer(p.directUrl));const b=mk("button","dk-tool-download","Baixar no PS4"),st=mk("p","dk-tool-status");b.type="button";const valid=p&&typeof p.url==="string"&&/^https:\/\/github\.com\/deckps\/PlayZone\/releases\/download\//i.test(p.url);b.disabled=!valid;
b.dataset.valid=String(!!valid);st.textContent=valid?"":"Arquivo PKG direto ainda não cadastrado.";st.hidden=!!valid;
b.onclick=()=>{const ip=String(el("ip")?.value||"").trim();if(!ip){alert("Informe o IP do PS4 na aba Conexão.");showPage("console");return}if(typeof PlayZone.installHomebrewGoldHen!=="function"){st.hidden=false;st.textContent="Instalação direta ainda não disponível nesta versão.";return}if(activeTool||PlayZone.directPkgBusy?.()){alert("Já existe um envio em andamento.");return}if(!confirm("Instalar "+(g.name||g.title)+" no PS4? Mantenha o Payload Server do GoldHEN ativo e o Decks aberto."))return;const id=++request;activeTool={id,key:shownKey};transferStates.set(shownKey,{message:"Preparando PKG…",busy:true,success:false,percent:null});paintToolTransfer();try{PlayZone.installHomebrewGoldHen(ip,p.url,String(g.name||g.title||"Homebrew"),id)}catch(e){window.dkToolInstallStatus(id,"Não foi possível iniciar a instalação.",false)}};
const cancel=mk("button","dk-tool-cancel","Cancelar envio");cancel.type="button";cancel.hidden=true;cancel.onclick=()=>{if(confirm("Cancelar o envio direto?")){PlayZone.cancelDirectPkg();st.textContent="Cancelando…";}};const actions=mk("div","dk-tool-actions"),progress=mk("div","dk-tool-progress"),fill=mk("i");progress.hidden=true;progress.setAttribute("role","progressbar");progress.setAttribute("aria-label","Progresso da transferência");progress.setAttribute("aria-valuemin","0");progress.setAttribute("aria-valuemax","100");progress.append(fill);st.setAttribute("role","status");actions.append(b,progress,st,cancel);if(hosted.length){if(!valid){b.style.display="none";st.style.display="none"}for(const item of hosted){const remote=mk("button","dk-tool-download","Baixar no PS4 • "+dkRemoteServer(item.directUrl)),copy=mk("button","full","Copiar link");remote.onclick=()=>startRemoteDownload(g,item);copy.onclick=()=>dkCopyRemote(item.directUrl);actions.append(remote,copy)}}section.append(actions);detail.append(section);showPage("dkToolDetail");detail.scrollTop=0;el("nav-catalog")?.classList.add("active");paintToolTransfer();
};})();

;(function(){
 const style=document.createElement("style");style.id="dkCompactHomebrewPanels";
 style.textContent=`
 body #catalog #homebrewSections{gap:6px!important;margin-top:8px!important}
 body #catalog #homebrewSections .hb-section{box-sizing:border-box!important;padding:9px 8px 5px!important;margin:0!important;min-width:0!important;width:100%!important;border-radius:12px!important;border:0!important;background:linear-gradient(180deg,#ffffff04,#ffffff02)!important;box-shadow:none!important}
 body #catalog #homebrewSections .hb-heading{display:flex!important;align-items:center!important;gap:5px!important;font-size:14px!important;font-weight:500!important;letter-spacing:.15px!important;line-height:1.3!important;color:#e5e5e5!important;border:0!important;padding:0 3px!important;margin:0 0 4px!important}
 body #catalog #homebrewSections .hb-heading:before{content:none!important;display:none!important}
 body #catalog #homebrewSections .hb-heading .dk-category-count{font-size:11px!important;margin-left:3px!important;color:#a8a8a8!important}
 body #catalog #homebrewSections .hb-track.hb-flow{height:clamp(138px,42vw,200px)!important;min-height:0!important;margin:0!important}
 body #catalog #homebrewSections .hb-flow-card{width:clamp(112px,44%,180px)!important}
 body #catalog #homebrewSections .hb-selected-name{font-size:13px!important;font-weight:600!important;line-height:1.3!important;margin:1px 3px 3px!important}
 body #catalog #homebrewSections .hb-selected-by{display:none!important}
 body #catalog #homebrewSections .hb-dots{gap:1px!important;align-items:center!important;margin:1px 0 0!important}
 body #catalog #homebrewSections .hb-dots[hidden]{display:none!important}
 body #catalog #homebrewSections .hb-dots button,body #catalog #homebrewSections .hb-dots button.active{display:grid!important;place-items:center!important;width:14px!important;height:18px!important;min-width:0!important;min-height:0!important;padding:0!important;background:transparent!important;border:0!important;box-shadow:none!important}
 body #catalog #homebrewSections .hb-dots button:before{content:"";display:block;width:5px;height:5px;border-radius:10px;background:#bdbdbd;opacity:.65}
 body #catalog #homebrewSections .hb-dots button.active:before{width:9px;background:#fff;opacity:1}
 body #catalog #homebrewSections .hb-empty{padding:8px 0!important;margin:0!important;font-size:12px!important}
 `;document.head.append(style);
})();
