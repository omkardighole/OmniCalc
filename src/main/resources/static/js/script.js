document.addEventListener('DOMContentLoaded', function () {
    initThemeToggle();
    initCategorySearch();
    initRecentCategories();
    initConverterPage();
    initCalculatorPage();
    renderCalculatorChart();
    initOmniAiChat();
    initFileStudio();
});

function initCategorySearch() {
    var searchInput = document.getElementById('categorySearch');
    var cards = Array.from(document.querySelectorAll('.searchable-card'));
    var emptyState = document.getElementById('noSearchResults');
    if (!searchInput || cards.length === 0) {
        return;
    }

    searchInput.addEventListener('input', function () {
        var query = searchInput.value.trim().toLowerCase();
        var visibleCount = 0;

        cards.forEach(function (card) {
            var name = (card.getAttribute('data-name') || '').toLowerCase();
            var desc = (card.getAttribute('data-desc') || '').toLowerCase();
            var matches = name.includes(query) || desc.includes(query);
            card.hidden = !matches;
            if (matches) {
                visibleCount++;
            }
        });

        if (emptyState) {
            emptyState.hidden = visibleCount > 0;
        }
    });
}

function initRecentCategories() {
    var RECENT_KEY = 'universalConverterRecent';
    var card = document.querySelector('.card[data-category-slug]');

    if (card) {
        var slug = card.getAttribute('data-category-slug');
        var name = card.getAttribute('data-category-name');
        var url = card.getAttribute('data-item-url') || ('/converter/' + encodeURIComponent(slug));
        var recent = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]');
        recent = recent.filter(function (item) { return item.url !== url; });
        recent.unshift({ slug: slug, name: name, url: url });
        localStorage.setItem(RECENT_KEY, JSON.stringify(recent.slice(0, 6)));
        return;
    }

    var recentSection = document.getElementById('recentSection');
    var recentList = document.getElementById('recentList');
    if (!recentSection || !recentList) {
        return;
    }

    var items = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]');
    if (items.length === 0) {
        return;
    }

    items.forEach(function (item) {
        var link = document.createElement('a');
        link.className = 'recent-chip';
        link.href = item.url || ('/converter/' + encodeURIComponent(item.slug));
        link.textContent = item.name;
        recentList.appendChild(link);
    });
    recentSection.hidden = false;
}

function initConverterPage() {
    var form = document.getElementById('converterForm');
    if (!form) {
        return;
    }

    var input = document.getElementById('inputValue');
    var secondaryGroup = document.getElementById('secondaryInputGroup');
    var secondaryInput = document.getElementById('secondaryValue');
    var primaryLabel = document.getElementById('primaryInputLabel');
    var secondaryLabel = document.getElementById('secondaryInputLabel');
    var sourceSelect = document.getElementById('sourceUnit');
    var targetSelect = document.getElementById('targetUnit');
    var swapBtn = document.getElementById('swapBtn');
    var clearBtn = document.getElementById('clearBtn');
    var autoToggle = document.getElementById('autoConvertToggle');
    var debounceTimer = null;

    function updateSecondaryField() {
        if (!secondaryGroup || !sourceSelect || !targetSelect) {
            return;
        }
        var s = sourceSelect.value;
        var t = targetSelect.value;
        if (s === 'DURATION' || t === 'DURATION') {
            secondaryGroup.hidden = false;
            primaryLabel.textContent = 'Start Time (HH:mm)';
            secondaryLabel.textContent = 'End Time (HH:mm)';
            input.placeholder = 'e.g. 09:30';
            secondaryInput.placeholder = 'e.g. 17:45';
        } else if (s === 'FUEL_COST' || t === 'FUEL_COST') {
            secondaryGroup.hidden = false;
            primaryLabel.textContent = 'Fuel Used (Liters)';
            secondaryLabel.textContent = 'Price per Liter';
            input.placeholder = 'e.g. 40';
            secondaryInput.placeholder = 'e.g. 105.50';
        } else if (s === 'DIST_EFF' || t === 'DIST_EFF') {
            secondaryGroup.hidden = false;
            primaryLabel.textContent = 'Distance Traveled (km)';
            secondaryLabel.textContent = 'Fuel Used (Liters)';
            input.placeholder = 'e.g. 450';
            secondaryInput.placeholder = 'e.g. 30';
        } else {
            secondaryGroup.hidden = true;
            primaryLabel.textContent = 'Value to Convert';
            input.placeholder = 'Enter value...';
        }
    }

    updateSecondaryField();
    if (sourceSelect) sourceSelect.addEventListener('change', updateSecondaryField);
    if (targetSelect) targetSelect.addEventListener('change', updateSecondaryField);

    if (swapBtn && sourceSelect && targetSelect) {
        swapBtn.addEventListener('click', function () {
            var temp = sourceSelect.value;
            sourceSelect.value = targetSelect.value;
            targetSelect.value = temp;
            updateSecondaryField();
            if (autoToggle && autoToggle.checked && input.value.trim() !== '') {
                form.submit();
            }
        });
    }

    if (clearBtn && input) {
        clearBtn.addEventListener('click', function () {
            input.value = '';
            if (secondaryInput) secondaryInput.value = '';
            input.focus();
            var resultPanel = document.querySelector('.result-panel');
            if (resultPanel) resultPanel.remove();
            var errorBox = document.querySelector('.alert-error');
            if (errorBox) errorBox.remove();
        });
    }

    if (input && autoToggle) {
        input.addEventListener('input', function () {
            if (!autoToggle.checked || !sourceSelect || sourceSelect.value === '') {
                return;
            }
            if (secondaryGroup && !secondaryGroup.hidden) {
                return;
            }
            clearTimeout(debounceTimer);
            debounceTimer = setTimeout(function () {
                if (input.value.trim() !== '') {
                    form.submit();
                }
            }, 600);
        });
    }
}

function initCalculatorPage() {
    var form = document.getElementById('calculatorForm');
    if (!form) {
        return;
    }

    // GST custom rate field
    var gstSelect = document.getElementById('gstRate');
    var customGstGroup = document.getElementById('customGstGroup');
    if (gstSelect && customGstGroup) {
        var toggleGst = function () {
            customGstGroup.hidden = gstSelect.value !== 'CUSTOM';
        };
        toggleGst();
        gstSelect.addEventListener('change', toggleGst);
    }

    // Date calculator DIFF vs ADD/SUBTRACT
    var dateOp = document.getElementById('dateOperation');
    var dateEndGroup = document.getElementById('dateEndGroup');
    var dateShiftGroup = document.getElementById('dateShiftGroup');
    var weekendToggle = document.getElementById('weekendToggleGroup');
    if (dateOp && dateEndGroup && dateShiftGroup) {
        var toggleDateMode = function () {
            var isDiff = dateOp.value === 'DIFF';
            dateEndGroup.hidden = !isDiff;
            dateShiftGroup.hidden = isDiff;
            if (weekendToggle) weekendToggle.hidden = !isDiff;
        };
        toggleDateMode();
        dateOp.addEventListener('change', toggleDateMode);
    }

    // BMI CM vs FT_IN
    var heightUnit = document.getElementById('heightUnit');
    var heightInches = document.getElementById('heightInches');
    var heightLabel = document.getElementById('heightPrimaryLabel');
    var heightPrimary = document.getElementById('heightPrimary');
    if (heightUnit && heightInches && heightLabel) {
        var toggleHeightMode = function () {
            var isFtIn = heightUnit.value === 'FT_IN';
            heightInches.hidden = !isFtIn;
            heightLabel.textContent = isFtIn ? 'Height (ft & in)' : 'Height (cm)';
            if (heightPrimary) {
                heightPrimary.placeholder = isFtIn ? 'Feet (e.g. 5)' : 'e.g. 175';
            }
        };
        toggleHeightMode();
        heightUnit.addEventListener('change', toggleHeightMode);
    }

    // Electricity multi-appliance rows
    var addBtn = document.getElementById('addApplianceBtn');
    var list = document.getElementById('applianceRows');
    if (addBtn && list) {
        var reindexRows = function () {
            var rows = list.querySelectorAll('.appliance-row');
            rows.forEach(function (row, idx) {
                var inputs = row.querySelectorAll('input, select');
                if (inputs.length >= 4) {
                    inputs[0].name = 'appliances[' + idx + '].name';
                    inputs[1].name = 'appliances[' + idx + '].power';
                    inputs[2].name = 'appliances[' + idx + '].powerUnit';
                    inputs[3].name = 'appliances[' + idx + '].hoursPerDay';
                }
            });
        };

        list.addEventListener('click', function (e) {
            if (e.target.classList.contains('remove-appliance-btn')) {
                var rows = list.querySelectorAll('.appliance-row');
                if (rows.length > 1) {
                    e.target.closest('.appliance-row').remove();
                    reindexRows();
                }
            }
        });

        addBtn.addEventListener('click', function () {
            var idx = list.querySelectorAll('.appliance-row').length;
            var row = document.createElement('div');
            row.className = 'appliance-row';
            row.innerHTML =
                '<input type="text" name="appliances[' + idx + '].name" placeholder="Appliance name">' +
                '<input type="text" name="appliances[' + idx + '].power" placeholder="Power">' +
                '<select name="appliances[' + idx + '].powerUnit" aria-label="Power unit">' +
                    '<option value="W">W</option><option value="KW">kW</option>' +
                '</select>' +
                '<input type="text" name="appliances[' + idx + '].hoursPerDay" placeholder="Hrs/day">' +
                '<button type="button" class="btn-secondary remove-appliance-btn" title="Remove row">✕</button>';
            list.appendChild(row);
        });
    }
}

function renderCalculatorChart() {
    var data = window.__calcChartData;
    var canvas = document.getElementById('calculatorChart');
    var legend = document.getElementById('chartLegend');
    if (!data || !canvas || !canvas.getContext) {
        return;
    }

    var ctx = canvas.getContext('2d');
    var w = canvas.width;
    var h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    var primaryColor = '#38bdf8';
    var secondaryColor = '#34d399';

    if (data.type === 'DOUGHNUT' && data.primarySeries && data.primarySeries.length >= 2) {
        var v1 = Number(data.primarySeries[0]) || 0;
        var v2 = Number(data.primarySeries[1]) || 0;
        var total = v1 + v2;
        if (total <= 0) return;

        var cx = w / 2;
        var cy = h / 2;
        var radius = Math.min(w, h) * 0.38;
        var angle1 = (v1 / total) * Math.PI * 2;

        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, radius, -Math.PI / 2, -Math.PI / 2 + angle1);
        ctx.closePath();
        ctx.fillStyle = primaryColor;
        ctx.fill();

        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, radius, -Math.PI / 2 + angle1, -Math.PI / 2 + Math.PI * 2);
        ctx.closePath();
        ctx.fillStyle = secondaryColor;
        ctx.fill();

        ctx.beginPath();
        ctx.arc(cx, cy, radius * 0.55, 0, Math.PI * 2);
        ctx.fillStyle = '#0f172a';
        ctx.fill();

        if (legend) {
            var p1 = ((v1 / total) * 100).toFixed(1);
            var p2 = ((v2 / total) * 100).toFixed(1);
            legend.innerHTML =
                '<span class="legend-item"><span class="legend-dot" style="background:' + primaryColor + '"></span>' +
                    data.labels[0] + ' (' + p1 + '%)</span>' +
                '<span class="legend-item"><span class="legend-dot" style="background:' + secondaryColor + '"></span>' +
                    data.labels[1] + ' (' + p2 + '%)</span>';
        }
    } else if (data.type === 'BAR' && data.labels && data.labels.length > 0) {
        var padLeft = 40;
        var padBottom = 28;
        var padTop = 16;
        var chartW = w - padLeft - 16;
        var chartH = h - padTop - padBottom;

        var maxVal = 0;
        data.secondarySeries.forEach(function (v) { maxVal = Math.max(maxVal, Number(v) || 0); });
        data.primarySeries.forEach(function (v) { maxVal = Math.max(maxVal, Number(v) || 0); });
        if (maxVal <= 0) return;

        var count = data.labels.length;
        var groupW = chartW / count;
        var barW = Math.max(4, Math.min(20, groupW * 0.35));

        ctx.strokeStyle = 'rgba(148, 163, 184, 0.25)';
        ctx.beginPath();
        ctx.moveTo(padLeft, padTop);
        ctx.lineTo(padLeft, padTop + chartH);
        ctx.lineTo(padLeft + chartW, padTop + chartH);
        ctx.stroke();

        ctx.font = '11px system-ui, sans-serif';
        ctx.textAlign = 'center';

        for (var i = 0; i < count; i++) {
            var gx = padLeft + i * groupW + groupW / 2;
            var h1 = ((Number(data.primarySeries[i]) || 0) / maxVal) * chartH;
            var h2 = ((Number(data.secondarySeries[i]) || 0) / maxVal) * chartH;

            ctx.fillStyle = primaryColor;
            ctx.fillRect(gx - barW - 1, padTop + chartH - h1, barW, h1);

            ctx.fillStyle = secondaryColor;
            ctx.fillRect(gx + 1, padTop + chartH - h2, barW, h2);

            if (count <= 12 || i % Math.ceil(count / 8) === 0 || i === count - 1) {
                ctx.fillStyle = '#94a3b8';
                ctx.fillText(data.labels[i].replace('Year ', 'Y').replace('Month ', 'M'), gx, h - 8);
            }
        }

        if (legend) {
            legend.innerHTML =
                '<span class="legend-item"><span class="legend-dot" style="background:' + primaryColor + '"></span>' +
                    data.primaryLabel + '</span>' +
                '<span class="legend-item"><span class="legend-dot" style="background:' + secondaryColor + '"></span>' +
                    data.secondaryLabel + '</span>';
        }
    }
}

function initThemeToggle() {
    var THEME_KEY = 'universalConverterTheme';
    var saved = localStorage.getItem(THEME_KEY) || 'dark';
    applyTheme(saved);

    var btn = document.getElementById('themeToggle');
    if (!btn) {
        return;
    }
    btn.addEventListener('click', function () {
        var current = document.documentElement.getAttribute('data-theme') === 'light' ? 'light' : 'dark';
        var next = current === 'light' ? 'dark' : 'light';
        localStorage.setItem(THEME_KEY, next);
        applyTheme(next);
    });

    function applyTheme(theme) {
        if (theme === 'light') {
            document.documentElement.setAttribute('data-theme', 'light');
        } else {
            document.documentElement.removeAttribute('data-theme');
        }
        var toggle = document.getElementById('themeToggle');
        if (toggle) {
            toggle.textContent = theme === 'light' ? '☀️' : '🌙';
        }
    }
}

function initOmniAiChat() {
    var CHAT_KEY = 'omniAiSessionHistory';
    var SUGGESTIONS = [
        'Convert 5 feet 8 inches to centimetres',
        'Calculate EMI for 10 lakh at 9% for 5 years',
        'What is 18% GST on 50000?',
        'Calculate my age if I was born on 7 May 2003',
        'Explain the difference between MB and MiB',
        'What calculators are available in this application?'
    ];
    var WELCOME = "Hi! I'm Omni AI, your Universal Converter & Calculator assistant. " +
        'Ask me to convert units, run EMI/SIP/GST/BMI/Age/Date/Electricity calculations, or explain formulas!';

    var fab = document.getElementById('omniFab');
    var drawer = document.getElementById('omniDrawer');
    var closeBtn = document.getElementById('omniCloseBtn');

    if (fab && drawer) {
        fab.addEventListener('click', function () {
            drawer.hidden = !drawer.hidden;
            if (!drawer.hidden) {
                var input = drawer.querySelector('.omni-input');
                if (input) input.focus();
            }
        });
    }
    if (closeBtn && drawer) {
        closeBtn.addEventListener('click', function () {
            drawer.hidden = true;
        });
    }

    var feeds = Array.from(document.querySelectorAll('[data-chat-feed]'));
    var suggestionBars = Array.from(document.querySelectorAll('[data-chat-suggestions]'));
    var forms = Array.from(document.querySelectorAll('[data-chat-form]'));
    var clearButtons = Array.from(document.querySelectorAll('.omni-clear-btn'));

    if (feeds.length === 0) {
        return;
    }

    function loadHistory() {
        var raw = sessionStorage.getItem(CHAT_KEY);
        if (!raw) {
            return [{ role: 'assistant', text: WELCOME, tag: 'Welcome' }];
        }
        try {
            var parsed = JSON.parse(raw);
            return Array.isArray(parsed) && parsed.length > 0
                ? parsed
                : [{ role: 'assistant', text: WELCOME, tag: 'Welcome' }];
        } catch (e) {
            return [{ role: 'assistant', text: WELCOME, tag: 'Welcome' }];
        }
    }

    function saveHistory(messages) {
        sessionStorage.setItem(CHAT_KEY, JSON.stringify(messages.slice(-40)));
    }

    function renderAll() {
        var history = loadHistory();
        feeds.forEach(function (feed) {
            feed.innerHTML = '';
            history.forEach(function (msg) {
                feed.appendChild(createMessageNode(msg));
            });
            feed.scrollTop = feed.scrollHeight;
        });
    }

    function createMessageNode(msg) {
        var wrapper = document.createElement('div');
        wrapper.className = 'omni-msg ' + (msg.role === 'user' ? 'user' : 'assistant');

        var bubble = document.createElement('div');
        bubble.className = 'omni-bubble';
        bubble.textContent = msg.text;
        wrapper.appendChild(bubble);

        if (msg.role === 'assistant') {
            var actions = document.createElement('div');
            actions.className = 'omni-msg-actions';

            if (msg.tag) {
                var tagSpan = document.createElement('span');
                tagSpan.textContent = msg.tag;
                actions.appendChild(tagSpan);
            }

            var copyBtn = document.createElement('button');
            copyBtn.type = 'button';
            copyBtn.className = 'omni-copy-btn';
            copyBtn.textContent = 'Copy';
            copyBtn.addEventListener('click', function () {
                if (navigator.clipboard) {
                    navigator.clipboard.writeText(msg.text);
                    copyBtn.textContent = 'Copied!';
                    setTimeout(function () { copyBtn.textContent = 'Copy'; }, 1500);
                }
            });
            actions.appendChild(copyBtn);
            wrapper.appendChild(actions);
        }

        return wrapper;
    }

    function showTyping() {
        feeds.forEach(function (feed) {
            var typing = document.createElement('div');
            typing.className = 'omni-msg assistant omni-typing-node';
            typing.innerHTML = '<div class="omni-bubble omni-typing"><span></span><span></span><span></span></div>';
            feed.appendChild(typing);
            feed.scrollTop = feed.scrollHeight;
        });
    }

    function hideTyping() {
        document.querySelectorAll('.omni-typing-node').forEach(function (el) { el.remove(); });
    }

    async function sendMessage(text) {
        var trimmed = (text || '').trim();
        if (!trimmed) {
            return;
        }

        var history = loadHistory();
        history.push({ role: 'user', text: trimmed });
        saveHistory(history);
        renderAll();
        showTyping();

        try {
            var response = await fetch('/api/ai/chat', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ message: trimmed })
            });

            hideTyping();
            if (response.status === 404) {
                appendAssistant(
                    'Omni AI chat interface is ready! Spring AI backend endpoints (/api/ai/chat) will be connected in Phase 2.',
                    'Phase 1 UI');
                return;
            }

            var payload = await response.json();
            if (!response.ok) {
                appendAssistant(payload.error || 'Unable to process your request right now.', 'Error');
                return;
            }

            var tag = payload.usedTools && payload.usedTools.length > 0
                ? 'Calculated via Java: ' + payload.usedTools.join(', ')
                : (payload.providerAvailable === false ? 'AI Unavailable' : 'AI Assistant');
            appendAssistant(payload.reply || 'No response generated.', tag);
        } catch (err) {
            hideTyping();
            appendAssistant('Network error reaching Omni AI backend. Please try again.', 'Connection Error');
        }
    }

    function appendAssistant(text, tag) {
        var history = loadHistory();
        history.push({ role: 'assistant', text: text, tag: tag });
        saveHistory(history);
        renderAll();
    }

    suggestionBars.forEach(function (bar) {
        SUGGESTIONS.slice(0, bar.getAttribute('data-chat-suggestions') === 'drawer' ? 3 : SUGGESTIONS.length)
            .forEach(function (promptText) {
                var chip = document.createElement('button');
                chip.type = 'button';
                chip.className = 'omni-suggestion-chip';
                chip.textContent = promptText;
                chip.addEventListener('click', function () {
                    sendMessage(promptText);
                });
                bar.appendChild(chip);
            });
    });

    forms.forEach(function (form) {
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var input = form.querySelector('.omni-input');
            if (!input) return;
            var val = input.value;
            input.value = '';
            sendMessage(val);
        });
    });

    clearButtons.forEach(function (btn) {
        btn.addEventListener('click', async function () {
            sessionStorage.removeItem(CHAT_KEY);
            renderAll();
            try {
                await fetch('/api/ai/clear', { method: 'POST' });
            } catch (ignored) {
                // Backend clear will activate in Phase 2
            }
        });
    });

    renderAll();
}

function initFileStudio() {
    var dropZone = document.getElementById('dropZone');
    var fileInput = document.getElementById('fileInput');
    var browseBtn = document.getElementById('browseFilesBtn');
    var clearBtn = document.getElementById('clearStudioFilesBtn');
    var errorBox = document.getElementById('studioErrorBox');
    var uploadedSection = document.getElementById('uploadedFilesSection');
    var uploadedGrid = document.getElementById('uploadedFilesGrid');
    var uploadedCount = document.getElementById('uploadedCount');
    var sheetPreviewPanel = document.getElementById('spreadsheetPreviewPanel');

    var convertBtn = document.getElementById('convertFilesBtn');
    var cancelBtn = document.getElementById('cancelConvertBtn');
    var batchZipBtn = document.getElementById('downloadBatchZipBtn');
    var progressBox = document.getElementById('conversionProgressBox');
    var progressBar = document.getElementById('conversionProgressBar');
    var progressText = document.getElementById('conversionProgressText');
    var resultsSection = document.getElementById('conversionResultsSection');
    var resultsList = document.getElementById('conversionResultsList');

    var qualityInput = document.getElementById('imageQuality');
    var qualityLabel = document.getElementById('qualityValueLabel');
    var studioSearch = document.getElementById('fileStudioSearch');

    var runPdfBtn = document.getElementById('runPdfToolBtn');
    var runDevBtn = document.getElementById('runDevTransformBtn');
    var copyDevBtn = document.getElementById('copyDevOutputBtn');
    var createArchiveBtn = document.getElementById('createArchiveBtn');

    if (!dropZone || !fileInput) {
        return;
    }

    var uploadedFiles = [];
    var convertedOutputIds = [];
    var currentAbortController = null;

    // Tab switching
    var tabButtons = Array.from(document.querySelectorAll('.studio-tab-trigger'));
    var tabPanels = Array.from(document.querySelectorAll('.studio-tab-panel'));
    tabButtons.forEach(function (btn) {
        btn.addEventListener('click', function () {
            var targetId = btn.getAttribute('data-tab');
            tabButtons.forEach(function (b) { b.classList.remove('active-module'); });
            btn.classList.add('active-module');
            tabPanels.forEach(function (panel) {
                panel.hidden = panel.id !== targetId;
            });
        });
    });

    if (studioSearch) {
        var studioCards = Array.from(document.querySelectorAll('.studio-module'));
        studioSearch.addEventListener('input', function () {
            var q = studioSearch.value.trim().toLowerCase();
            studioCards.forEach(function (card) {
                var name = (card.getAttribute('data-name') || '').toLowerCase();
                card.hidden = !name.includes(q);
            });
        });
    }

    if (qualityInput && qualityLabel) {
        qualityInput.addEventListener('input', function () {
            qualityLabel.textContent = qualityInput.value;
        });
    }

    if (browseBtn) {
        browseBtn.addEventListener('click', function (e) {
            e.stopPropagation();
            fileInput.click();
        });
    }

    dropZone.addEventListener('click', function () {
        fileInput.click();
    });

    dropZone.addEventListener('dragover', function (e) {
        e.preventDefault();
        dropZone.classList.add('drag-over');
    });

    dropZone.addEventListener('dragleave', function () {
        dropZone.classList.remove('drag-over');
    });

    dropZone.addEventListener('drop', function (e) {
        e.preventDefault();
        dropZone.classList.remove('drag-over');
        if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length > 0) {
            uploadSelectedFiles(e.dataTransfer.files);
        }
    });

    fileInput.addEventListener('change', function () {
        if (fileInput.files && fileInput.files.length > 0) {
            uploadSelectedFiles(fileInput.files);
            fileInput.value = '';
        }
    });

    function showError(msg) {
        if (!errorBox) return;
        errorBox.textContent = msg;
        errorBox.hidden = false;
    }

    function hideError() {
        if (errorBox) {
            errorBox.textContent = '';
            errorBox.hidden = true;
        }
    }

    async function uploadSelectedFiles(fileList) {
        hideError();
        var formData = new FormData();
        Array.from(fileList).forEach(function (file) {
            formData.append('files', file);
        });

        try {
            var res = await fetch('/api/files/upload', { method: 'POST', body: formData });
            var data = await res.json();
            if (!res.ok) {
                showError(data.error || 'Upload failed.');
                return;
            }
            uploadedFiles = uploadedFiles.concat(data);
            renderUploadedFiles();
        } catch (err) {
            showError('Network error while uploading file(s).');
        }
    }

    function renderUploadedFiles() {
        if (!uploadedGrid || !uploadedSection) return;
        uploadedGrid.innerHTML = '';
        uploadedCount.textContent = uploadedFiles.length;
        uploadedSection.hidden = uploadedFiles.length === 0;
        if (sheetPreviewPanel) {
            sheetPreviewPanel.hidden = true;
            sheetPreviewPanel.innerHTML = '';
        }

        uploadedFiles.forEach(function (file) {
            var card = document.createElement('div');
            card.className = 'file-preview-card';

            var details = [escapeHtml(file.detectedFormat), escapeHtml(file.formattedSize)];
            if (file.width) details.push(file.width + '×' + file.height + ' px');
            if (file.pageCount) details.push(file.pageCount + ' page(s)');
            if (file.sheetCount) details.push(file.sheetCount + ' sheet(s)');
            if (file.encrypted) details.push('🔒 Encrypted');

            var thumbHtml = file.previewUrl
                ? '<img class="file-thumb" src="' + file.previewUrl + '" alt="' + escapeHtml(file.originalFilename) + '">'
                : '<div class="file-thumb" style="display:flex;align-items:center;justify-content:center;font-size:2rem;">📄</div>';

            card.innerHTML =
                thumbHtml +
                '<div class="file-meta-name">' + escapeHtml(file.originalFilename) + '</div>' +
                '<div class="file-meta-info">' + details.join(' · ') + '</div>';
            uploadedGrid.appendChild(card);

            if (file.previewRows && file.previewRows.length > 0 && sheetPreviewPanel) {
                renderSpreadsheetPreview(file.previewRows);
            }
        });
    }

    function renderSpreadsheetPreview(rows) {
        if (!sheetPreviewPanel || rows.length === 0) return;
        var html = '<table class="data-table"><tbody>';
        rows.forEach(function (row, idx) {
            html += '<tr>';
            row.forEach(function (cell) {
                html += idx === 0
                    ? '<th>' + escapeHtml(cell) + '</th>'
                    : '<td>' + escapeHtml(cell) + '</td>';
            });
            html += '</tr>';
        });
        html += '</tbody></table>';
        sheetPreviewPanel.innerHTML = html;
        sheetPreviewPanel.hidden = false;
    }

    if (convertBtn) {
        convertBtn.addEventListener('click', async function () {
            if (uploadedFiles.length === 0) {
                showError('Please upload at least one file first.');
                return;
            }
            hideError();
            convertedOutputIds = [];
            if (batchZipBtn) batchZipBtn.hidden = true;
            resultsSection.hidden = false;
            resultsList.innerHTML = '';
            progressBox.hidden = false;
            cancelBtn.hidden = false;
            convertBtn.disabled = true;

            currentAbortController = new AbortController();
            var targetFormat = document.getElementById('targetFormatSelect').value;
            var quality = parseInt(document.getElementById('imageQuality').value, 10);
            var rotateDegrees = parseInt(document.getElementById('rotateDegrees').value, 10);
            var flipMode = document.getElementById('flipMode').value;
            var maintainAspectRatio = document.getElementById('maintainAspectRatio').checked;
            var allSheets = document.getElementById('allSheetsCheckbox').checked;
            var widthVal = document.getElementById('resizeWidth').value;
            var heightVal = document.getElementById('resizeHeight').value;
            var cropXVal = document.getElementById('cropX').value;
            var cropYVal = document.getElementById('cropY').value;
            var cropWVal = document.getElementById('cropWidth').value;
            var cropHVal = document.getElementById('cropHeight').value;
            var sheetIdxVal = document.getElementById('sheetIndexInput').value;
            var slideRangeVal = document.getElementById('slideRangeInput').value;
            var bitrateVal = document.getElementById('mediaBitrate').value;
            var resolutionVal = document.getElementById('mediaResolution').value;

            for (var i = 0; i < uploadedFiles.length; i++) {
                var file = uploadedFiles[i];
                progressText.textContent = 'Converting ' + (i + 1) + ' of ' + uploadedFiles.length + ': ' + file.originalFilename;
                progressBar.style.width = Math.round((i / uploadedFiles.length) * 100) + '%';

                var payload = {
                    fileId: file.fileId,
                    targetFormat: targetFormat,
                    quality: quality,
                    width: widthVal ? parseInt(widthVal, 10) : null,
                    height: heightVal ? parseInt(heightVal, 10) : null,
                    maintainAspectRatio: maintainAspectRatio,
                    rotateDegrees: rotateDegrees,
                    flipMode: flipMode,
                    cropX: cropXVal ? parseInt(cropXVal, 10) : null,
                    cropY: cropYVal ? parseInt(cropYVal, 10) : null,
                    cropWidth: cropWVal ? parseInt(cropWVal, 10) : null,
                    cropHeight: cropHVal ? parseInt(cropHVal, 10) : null,
                    sheetIndex: sheetIdxVal ? parseInt(sheetIdxVal, 10) : 0,
                    allSheets: allSheets,
                    slideRange: slideRangeVal,
                    bitrate: bitrateVal,
                    resolution: resolutionVal
                };

                try {
                    var res = await fetch('/api/files/convert', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify(payload),
                        signal: currentAbortController.signal
                    });
                    var data = await res.json();
                    if (!res.ok) {
                        appendFailedResult(file.originalFilename, data.error || 'Conversion failed.');
                    } else {
                        convertedOutputIds.push(data.outputFileId);
                        appendSuccessResult(data);
                    }
                } catch (err) {
                    if (err.name === 'AbortError') {
                        appendFailedResult(file.originalFilename, 'Cancelled by user.');
                        break;
                    }
                    appendFailedResult(file.originalFilename, 'Network error during conversion.');
                }
            }

            progressBar.style.width = '100%';
            progressText.textContent = 'Done.';
            cancelBtn.hidden = true;
            convertBtn.disabled = false;
            currentAbortController = null;
            if (batchZipBtn && convertedOutputIds.length > 1) {
                batchZipBtn.hidden = false;
            }
        });
    }

    if (batchZipBtn) {
        batchZipBtn.addEventListener('click', async function () {
            if (convertedOutputIds.length === 0) return;
            hideError();
            var res = await fetch('/api/files/archive/create', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ fileIds: convertedOutputIds, targetFormat: 'zip' })
            });
            var data = await res.json();
            if (!res.ok) {
                showError(data.error || 'Failed to create batch ZIP.');
            } else {
                appendSuccessResult(data);
            }
        });
    }

    if (runPdfBtn) {
        runPdfBtn.addEventListener('click', async function () {
            if (uploadedFiles.length === 0) {
                showError('Upload at least one PDF first.');
                return;
            }
            hideError();
            var op = document.getElementById('pdfOperationSelect').value;
            var payload = {
                fileId: uploadedFiles[0].fileId,
                fileIds: uploadedFiles.map(function (f) { return f.fileId; }),
                pdfOperation: op,
                pageRange: document.getElementById('pdfPageRange').value,
                password: document.getElementById('pdfPassword').value,
                watermarkText: document.getElementById('pdfWatermarkText').value,
                watermarkImageFileId: uploadedFiles.length > 1 ? uploadedFiles[1].fileId : '',
                rotateDegrees: parseInt(document.getElementById('pdfRotateAngle').value, 10),
                blankPageAfter: parseInt(document.getElementById('pdfBlankAfter').value || '1', 10),
                blankPageCount: parseInt(document.getElementById('pdfBlankCount').value || '1', 10)
            };

            resultsSection.hidden = false;
            var res = await fetch('/api/pdf/operate', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            var data = await res.json();
            if (!res.ok) {
                showError(data.error || 'PDF operation failed.');
            } else {
                appendSuccessResult(data);
            }
        });
    }

    if (runDevBtn) {
        runDevBtn.addEventListener('click', async function () {
            hideError();
            var rawText = document.getElementById('devInputArea').value;
            var op = document.getElementById('devOperationSelect').value;
            var res = await fetch('/api/files/dev-transform', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ rawText: rawText, devOperation: op })
            });
            var data = await res.json();
            if (!res.ok) {
                showError(data.error || 'Transformation failed.');
            } else {
                document.getElementById('devOutputArea').value = data.output || '';
            }
        });
    }

    if (copyDevBtn) {
        copyDevBtn.addEventListener('click', function () {
            var out = document.getElementById('devOutputArea');
            if (out && navigator.clipboard) {
                navigator.clipboard.writeText(out.value);
                copyDevBtn.textContent = 'Copied!';
                setTimeout(function () { copyDevBtn.textContent = 'Copy Output'; }, 1500);
            }
        });
    }

    if (createArchiveBtn) {
        createArchiveBtn.addEventListener('click', async function () {
            if (uploadedFiles.length === 0) {
                showError('Upload at least one file to bundle into an archive.');
                return;
            }
            hideError();
            var fmt = document.getElementById('archiveFormatSelect').value;
            resultsSection.hidden = false;
            var res = await fetch('/api/files/archive/create', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    fileIds: uploadedFiles.map(function (f) { return f.fileId; }),
                    targetFormat: fmt
                })
            });
            var data = await res.json();
            if (!res.ok) {
                showError(data.error || 'Archive creation failed.');
            } else {
                appendSuccessResult(data);
            }
        });
    }

    if (cancelBtn) {
        cancelBtn.addEventListener('click', function () {
            if (currentAbortController) {
                currentAbortController.abort();
            }
        });
    }

    if (clearBtn) {
        clearBtn.addEventListener('click', async function () {
            hideError();
            uploadedFiles = [];
            convertedOutputIds = [];
            if (batchZipBtn) batchZipBtn.hidden = true;
            renderUploadedFiles();
            if (resultsList) resultsList.innerHTML = '';
            if (resultsSection) resultsSection.hidden = true;
            if (progressBox) progressBox.hidden = true;
            try {
                await fetch('/api/files/clear', { method: 'POST' });
            } catch (ignored) {
            }
        });
    }

    function appendSuccessResult(data) {
        var card = document.createElement('div');
        card.className = 'result-file-card';
        var previewHtml = '';
        if (data.previewUrl && !data.outputFilename.toLowerCase().endsWith('.pdf')) {
            previewHtml = '<img class="file-thumb" src="' + data.previewUrl + '" alt="' + escapeHtml(data.outputFilename) + '">';
        }
        var dimText = data.outputWidth ? ('<br>Dimensions: ' + data.outputWidth + '×' + data.outputHeight + ' px') : '';
        card.innerHTML =
            previewHtml +
            '<div class="file-meta-name">' + escapeHtml(data.outputFilename) + '</div>' +
            '<div class="file-meta-info">' + escapeHtml(data.message) + dimText + '</div>' +
            '<a class="btn-primary" href="' + data.downloadUrl + '" download>Download</a>';
        resultsList.appendChild(card);
    }

    function appendFailedResult(filename, errMsg) {
        var card = document.createElement('div');
        card.className = 'result-file-card';
        card.innerHTML =
            '<div class="file-meta-name">' + escapeHtml(filename) + '</div>' +
            '<div class="alert-error" style="margin-top:0;">' + escapeHtml(errMsg) + '</div>';
        resultsList.appendChild(card);
    }

    function escapeHtml(str) {
        return String(str || '')
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }
}
