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
    if (remoteBusy || downloadHistory.some(function(x){return x.active;})) {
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

    if (data.state === "completed" && data.verified) {
        item.status = "Download concluído"; item.active = false; item.speed = null; item.remaining = -1;
    } else if (data.state === "cancelled") {
        item.status = "Cancelado"; item.active = false;
    } else if (Number(data.error) !== 0) {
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
            var controls = makeElement("div", "");
            controls.style.cssText="display:flex;gap:8px;flex-wrap:wrap;margin-top:10px";
            var paused = item.consoleState === "paused";
            [[paused?"Retomar":"Pausar",paused?"resume":"pause"],["Cancelar","cancel"]].forEach(function(pair){
                var button=makeElement("button","clear-button pz-stop",pair[0]);
                button.disabled=!connected || !!downloadControlPending || item.consoleState==="cancelling";
                button.onclick=function(){
                    if(downloadControlPending)return;
                    if(pair[1]==="cancel"&&!confirm("Cancelar o download no PS4?"))return;
                    downloadControlPending=pair[1];
                    renderHistory();
                    try{PlayZone.controlDownload(item.ip,pair[1]);}
                    catch(e){downloadControlPending="";renderHistory();alert("Falha ao enviar comando.");}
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


var downloadControlPending="";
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
i.percent=Number(d.percent)||0;
i.remaining=Number(d.remaining);
if(i.remaining>=4294967295||!Number.isFinite(i.remaining))i.remaining=-1;
i.consoleState=d.state||"";
if(d.state==="cancelled"){
i.status="Cancelado";i.active=false;i.speed=null;i.remaining=-1;
}else if(d.state==="paused"||d.state==="cancelling"){
i.status=d.state==="paused"?"Pausado":"Cancelando";i.speed=null;i.remaining=-1;
}else if(Number(d.error)!==0){
i.status="Erro informado pelo console";
i.active=false;
}else if(d.state==="completed"&&d.verified){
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
/* PLAYZONE - CATALOGO ONLINE */
(function(){
  var url="https://raw.githubusercontent.com/nicolasantosps-dev/PlayZone/main/app/src/main/assets/games.json";

  async function syncCatalog(){
    try{
      var response=await fetch(url+"?t="+Date.now());
      if(!response.ok)throw new Error("HTTP");
      var data=await response.json();
      if(!Array.isArray(data))return;

      games=data.sort(function(a,b){
        return (a.name||"").localeCompare(
          b.name||"","pt-BR",
          {sensitivity:"base",numeric:true}
        );
      });

      renderCategories();
      renderGames();
    }catch(e){
      console.log("Mantendo catalogo local.");
    }
  }

  if(document.readyState==="loading"){
    document.addEventListener("DOMContentLoaded",syncCatalog);
  }else{
    syncCatalog();
  }
})();
/* PLAYZONE - SINCRONIZACAO NATIVA */
function onCatalogSynced(data){
  if(!data||!Array.isArray(data.games))return;

  games=data.games.sort(function(a,b){
    return (a.name||"").localeCompare(
      b.name||"","pt-BR",
      {sensitivity:"base",numeric:true}
    );
  });

  renderCategories();
  renderGames();
}

(function(){
  function sync(){
    try{
      PlayZone.syncCatalog();
    }catch(e){
      console.log("Mantendo catalogo local.");
    }
  }

  if(document.readyState==="loading"){
    document.addEventListener("DOMContentLoaded",sync);
  }else{
    sync();
  }
})();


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

(function(){function addTests(){var anchor=el("status");if(!anchor)return;var panel=document.createElement("div");panel.style.cssText="display:flex;gap:8px;flex-wrap:wrap;margin:12px 0";["test.txt","test-8mb.bin"].forEach(function(file){var b=document.createElement("button");b.textContent="Testar "+file;b.style.cssText="background:#c81020;color:white;border:0;border-radius:8px;padding:10px";b.onclick=function(){startRemoteDownload({name:file},{name:file,directUrl:"https://playzonestore.pages.dev/"+file});};panel.appendChild(b);});anchor.insertAdjacentElement("afterend",panel);}if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",addTests);else addTests();})();

function onDownloadControl(d){downloadControlPending="";if(!d.ok){alert("Comando não aceito. O download pode já ter terminado.");}else{var i=downloadHistory.find(function(x){return x.active&&x.ip===d.ip;});if(i){i.consoleState=d.action==="pause"?"paused":d.action==="resume"?"downloading":"cancelling";i.status=d.action==="pause"?"Pausado":d.action==="resume"?"Baixando no console":"Cancelando";saveHistory();}}renderHistory();pollDownloads();}
