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

            var stop = makeElement(
                "button",
                "clear-button pz-stop",
                "Parar acompanhamento"
            );

            stop.onclick = function() {

                if (!confirm(
                    "Parar apenas o acompanhamento? " +
                    "O download continuará no PS4."
                )) return;

                item.active = false;

                item.status =
                    "Acompanhamento encerrado";

                delete samples[taskKey(item)];

                saveHistory();
                renderHistory();
            };

            details.appendChild(stop);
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

/* FIM DA ATUALIZACAO PLAYZONE */
                        
