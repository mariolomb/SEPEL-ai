<style>
    .citazione-ai {
        display: inline-block;
        font-size: 0.85em;
        font-weight: 600;
        color: #1769aa;
        text-decoration: none;
        background-color: #edf4fb;
        border-radius: 4px;
        padding: 0 4px;
        margin: 0 2px;
    }
    .citazione-ai:hover {
        background-color: #d7e8f8;
        text-decoration: none;
    }
    .testo-risposta-ai {
        white-space: pre-wrap;
    }
</style>

<script type="module">

    import Application from '../../js/application.js';

    let allMattersPromise;
    let selectedHistoryPrompt = null;

    function scrollToBottom() {
        const $chatBody = $("#chat-messages");
        $chatBody.scrollTop($chatBody.prop("scrollHeight"));
    }

    function addUserMessage($messageElement, msg) {
        $messageElement.addClass("user");
        $messageElement.append(
                $("<img>")
                .attr("src", "/images/user2.png")
                .attr("alt", Application.CONSTANTS.USER_ROLE)
                );
        const $messageDiv = $("<div>").addClass("message-content");
        $messageDiv.html("<b>${loggedUser.codice}</b><br />" + msg.text);
        $messageElement.append($messageDiv);
        return $messageDiv;
    }

    function addRatingStars($messageDiv, id) {
        const ratingHtml = '<div class="rating-container"><p class="rating-label">Valuta la risposta:</p><div class="rating"><span class="star" data-value="1">★</span><span class="star" data-value="2">★</span><span class="star" data-value="3">★</span><span class="star" data-value="4">★</span><span class="star" data-value="5">★</span>';
        $messageDiv.append(ratingHtml);
        $messageDiv.find(".star").on("click", function() {
            let ratingValue = $(this).data("value");
            $(this).parent().find(".star").each(function() {
                $(this).toggleClass("selected", $(this).data("value") <= ratingValue);
            });
            Application.updateRating(id, ratingValue);
        });
    }
    
    function addClausola($messageDiv, id) {
        const clausolaHtml = '<div class="clausola-container">Le risposte fornite da Tutor-AI sono frutto di un\'elaborazione basata su materiali di proprietà intellettuale di Sepel editrice. E\' severamente vietata la riproduzione o il riutilizzo, anche parziale, senza espressa autorizzazione delel risposte cosi ottenut. Tale divieto richiama e fa salvi, in ogni caso, tutti i diritti e le azioni di tutela relativi alla proprietà letteraria e scientifica, ai marchi, ai brevetti, nonché ai diritti di esclusività di pubblicazione.</div>'
        $messageDiv.append(clausolaHtml);
    }

   function preparaCitazioni(msg) {
    const documents = msg.attachments || [];
    const codici = new Map();
    const numeri = new Map();
    const fonti = [];
    documents.forEach(doc => {
        (doc.codiciFonti || []).forEach(codice => {
            codici.set(codice, doc);
        });
    });
    const testo = (msg.text || "").replace(/\[(F\d+)\]/g, (match, codice) => {
        const doc = codici.get(codice);
        if (!doc) {
            return match;
        }
        if (!numeri.has(doc.id)) {
            const numero = fonti.length + 1;
            numeri.set(doc.id, numero);
            fonti.push({...doc, numeroCitazione: numero});
        }
        return "[" + numeri.get(doc.id) + "]";
    });
    documents.forEach(doc => {
        if (!numeri.has(doc.id)) {
            fonti.push(doc);
        }
    });
    return {testo, fonti};
    }
    
    function collegaCitazioni($testo, fonti) {
        const riferimenti = new Map();
        fonti.forEach(doc => {
            if (doc.numeroCitazione && doc.link) {
                riferimenti.set(String(doc.numeroCitazione), doc);
            }
        });
        const walker = document.createTreeWalker(
                $testo[0], NodeFilter.SHOW_TEXT);
        const nodi = [];
        while (walker.nextNode()) {
            const nodo = walker.currentNode;
            if (!nodo.parentElement.closest("a, pre, code, script, style")) {
                nodi.push(nodo);
            }
        }
        nodi.forEach(nodo => {
            const testo = nodo.nodeValue;
            const regex = /\[(\d+)\]/g;
            const fragment = document.createDocumentFragment();
            let posizione = 0;
            let match;
            while ((match = regex.exec(testo)) !== null) {
                const doc = riferimenti.get(match[1]);
                if (!doc) {
                    continue;
                }
                fragment.appendChild(document.createTextNode(
                        testo.slice(posizione, match.index)));
                const link = document.createElement("a");
                link.href = doc.link;
                link.target = "_blank";
                link.rel = "noopener noreferrer";
                link.className = "citazione-ai";
                link.title = doc.titolo || "";
                link.textContent = match[0];
                fragment.appendChild(link);
                posizione = regex.lastIndex;
            }
            if (posizione > 0) {
                fragment.appendChild(document.createTextNode(
                        testo.slice(posizione)));
                nodo.parentNode.replaceChild(fragment, nodo);
            }
        });
    }
    
    function addTutorMessage($messageElement, msg, index, lastTutorIndex, isRequest) {
        $messageElement.addClass("tutor");
        $messageElement.append(
                $("<img>")
                .attr("src", "/images/tutor.png")
                .attr("alt", Application.CONSTANTS.SYSTEM_ROLE)
        );
        const $messageDiv = $("<div>").addClass("message-content");
        const $testo = $("<div>").addClass("testo-risposta-ai");
        const citazioni = preparaCitazioni(msg);
        $messageDiv.append($testo);
        $messageElement.append($messageDiv);
        if (index === lastTutorIndex && isRequest) {
            Application.typeMessage(citazioni.testo, $testo).then(() => {
                collegaCitazioni($testo, citazioni.fonti);
                addAttachments($messageDiv, citazioni.fonti);
                addRatingStars($messageDiv, msg.id);
                addClausola($messageDiv, msg.id);
                scrollToBottom();
            });
        } else {
            $testo.text(citazioni.testo);
            collegaCitazioni($testo, citazioni.fonti);
            addAttachments($messageDiv, citazioni.fonti);
        }
    }
    
    function addAttachments($messageDiv, documents) {
        if (!documents || documents.length === 0) {
            return;
        }
        const $documentList = $("<ul>").addClass("document-list");
        documents.forEach(doc => {
            const data = doc.data ? Application.formatDate(new Date(doc.data)) : "";
            const prefisso = doc.numeroCitazione
                    ? "[" + doc.numeroCitazione + "] " : "";
            const $documentItem = $("<li>")
                    .attr("title", doc.titolo)
                    .addClass("tooltip-item");
            const descrizione = prefisso + doc.tipoContenuto + " " + data;
            if (doc.link) {
                const $documentLink = $("<a>")
                        .attr("href", doc.link)
                        .attr("target", "_blank")
                        .attr("rel", "noopener noreferrer")
                        .attr("title", doc.titolo)
                        .text(descrizione);
                $documentItem.append($documentLink);
            } else {
                $documentItem.text(descrizione);
            }
            $documentList.append($documentItem);
        });
        $messageDiv.append($documentList);
        $documentList.find(".tooltip-item").tooltip({
            trigger: "hover",
            delay: {show: 0, hide: 0},
            animation: true
        });
    }
    
    function deleteCronologia(id) {
        Application.showConfirmModal("Confermi la cancellazione della cronologia ?", () => {
            Application.deleteCronologia().then(response => {
                showCronologia();
            });
        });
    }
    
    function showCronologia() {
        Application.getCronologia().then(response => {
            const cronologia = response.result;
            const $cronologia = $("#cronologia");
            $cronologia.html('');

            cronologia.forEach(item => {
                const formattedDate = new Date(item.data).toLocaleDateString('it-IT', {
                    day: '2-digit', month: '2-digit', year: 'numeric'
                });
                const $item = $("<button>").attr("type", "button").addClass("cronologia-item").attr("title", item.prompt).toggleClass("active", item.prompt === selectedHistoryPrompt).on("click", function () {
                    selectedHistoryPrompt = item.prompt;
                    $cronologia.find(".cronologia-item").removeClass("active");
                    $(this).addClass("active");
                    sendCronologia(item.prompt);
                });
                const $icon = $("<i>").addClass("fas fa-comment-alt cronologia-icon").attr("aria-hidden", "true");
                const $text = $("<span>").addClass("cronologia-text").append($("<span>").addClass("cronologia-date").text(formattedDate), $("<span>").addClass("cronologia-title").text(item.prompt));
                $item.append($icon, $text);
                $cronologia.append($item);
            });
        });
    }
    
    function resetChat() {
       return Application.resetChat().then(response => {
            showMessages(false);
       });
    }
    
    async function sendCronologia(prompt) {
        await Application.resetChat();
        await showMessages(false);
        $("#user-text").val(prompt);
        sendMessage();
    }

    function showMessages(isRequest) {
        return Application.getChatSession().then(response => {
            const chatSession = response.result;
            const $chatMessages = $("#chat-messages");
            $chatMessages.html('');
            const messages = chatSession.messages;
            const isWelcome = messages.length === 0 || (messages.length === 1 && messages[0].role === Application.CONSTANTS.SYSTEM_ROLE && /^Ciao .* come posso aiutarti oggi\?$/.test(messages[0].text || ""));
            if (isWelcome) {
                $chatMessages.append(document.getElementById("tutor-welcome-template").content.cloneNode(true));
                return;
            }
            const lastTutorIndex = chatSession.messages.map(msg => msg.role).lastIndexOf(Application.CONSTANTS.SYSTEM_ROLE);
            chatSession.messages.forEach((msg, index) => {
                const $messageElement = $("<div>").addClass("message");
                if (msg.role === Application.CONSTANTS.USER_ROLE) {
                    addUserMessage($messageElement, msg);
                } else if (msg.role === Application.CONSTANTS.SYSTEM_ROLE) {
                    addTutorMessage($messageElement, msg, index, lastTutorIndex, isRequest);
                } else {
                    console.log("ROLE ERROR");
                }
                $chatMessages.append($messageElement);
                scrollToBottom();
            });
        });
    }

    function sendMessage() {
        const userMessage = $("#user-text").val().trim();
        if (!userMessage) {
            return;
        }
        const $chatMessages = $("#chat-messages");
        const $messageElement = $("<div>").addClass("message");
        $chatMessages.find(".tutor-welcome").remove();
        const msg = {};
        msg.text = userMessage;
        msg.attachments = [];
        const $messageDiv = addUserMessage($messageElement, msg);

        //prima lo rimuove da tutti gli altri elementi message
        $(".loading-animation").remove();
        const loadingHtml = '<br /><br /><div class="loading-animation" class="loading"><span class="dot"></span><span class="dot"></span><span class="dot"></span></div>';
        $messageDiv.append(loadingHtml);

        $chatMessages.append($messageElement);
        scrollToBottom();

        const $loading = $(".loading-animation");
        $loading.css("display", "flex");

        loadAllMatters().then(matters => Application.processTutorQuery({
            searchTerm: userMessage,
            requestedMatters: matters
        })).then(response => {
            $loading.hide();
            showMessages(true);
            showCronologia();
        }).catch(error => {
            $loading.hide();
        });

        $("#user-text").val("");
        //$("#chat-messages").scrollTop(chatMessages[0].scrollHeight);
    }

    function loadAllMatters() {
        if (!allMattersPromise) {
            allMattersPromise = Application.loadMaterie().then(response => Array.from(new Set(response.result))).catch(error => {
                allMattersPromise = null;
                throw error;
            });
        }
        return allMattersPromise;
    }

    $(document).ready(function () {
        Application.test();
        $("#send-button").on("click", function () {
            sendMessage();
        });
        $("#resetchat-button").on("click", function () {
            selectedHistoryPrompt = null;
            $("#cronologia .cronologia-item").removeClass("active");
            resetChat();
        });
         $("#deleteCronologia-button").on("click", function () {
            deleteCronologia();
        });
        showMessages(false);
        showCronologia();

        $("#logout-button").click(function () {
            window.location.href = "LOGOUT.do";
        });
    });
</script>
<template id="tutor-welcome-template">
    <section class="tutor-welcome">
        <div class="welcome-mark"><i class="fas fa-landmark" aria-hidden="true"></i></div>
        <div class="welcome-kicker">LA COMPETENZA SEPEL, AL TUO FIANCO</div>
        <h2>Tutor AI <span>2.0</span></h2>
        <p class="welcome-lead">L’intelligenza artificiale specializzata nei servizi demografici.</p>
        <p class="welcome-description">Un nuovo motore di ricerca intelligente al servizio della tua attività professionale. Formula un quesito e consulta le fonti della risposta.</p>
        <div class="welcome-features">
            <div><i class="fas fa-book-open" aria-hidden="true"></i><strong>29.000+</strong><span>Documenti specialistici</span></div>
            <div><i class="fas fa-search" aria-hidden="true"></i><strong>Ricerca semantica</strong><span>Oltre le parole chiave</span></div>
            <div><i class="fas fa-link" aria-hidden="true"></i><strong>Fonti consultabili</strong><span>Riferimenti documentali</span></div>
        </div>
        <p class="welcome-hint"><i class="fas fa-arrow-down" aria-hidden="true"></i> Scrivi il tuo quesito nel campo sottostante</p>
    </section>
</template>
<div class="chat-container">
    <div class="chat-header">
        <div class="tutor-brand"><div class="tutor-brand-icon"><i class="fas fa-landmark" aria-hidden="true"></i></div><div><div class="tutor-eyebrow">SEPEL · ASSISTENTE SPECIALISTICO</div><h1>Tutor AI <span class="tutor-version">2.0</span></h1></div></div>
        <div class="chat-button-container">
            <button class="btn btn-outline-secondary btn-sm" id="resetchat-button"><i class="fas fa-plus" aria-hidden="true"></i> Nuova chat</button>
            <button class="btn btn-outline-secondary btn-sm" id="logout-button"><i class="fas fa-sign-out-alt" aria-hidden="true"></i> Esci</button>
        </div>
    </div>
    <div class="chat-body" id="chat-messages">
    </div>
    <div class="chat-footer">
        <textarea placeholder="Scrivi il tuo quesito sui servizi demografici…" aria-label="Scrivi il tuo quesito" id="user-text" rows="3" class="form-control chat-input"></textarea>
        <button class="send-btn" id="send-button" title="Invia domanda" aria-label="Invia domanda"><i class="fas fa-paper-plane"></i></button>
    </div>
</div>
