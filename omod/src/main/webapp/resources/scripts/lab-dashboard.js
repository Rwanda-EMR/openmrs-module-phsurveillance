/*
 * Laboratory Dashboard charts: small dependency-free SVG charts (works offline).
 * Thin marks, rounded data ends, hairline grid, hover tooltips; every chart also has a table view
 * in the page, so a tooltip is never the only way to read a value.
 */
(function () {
    var NS = 'http://www.w3.org/2000/svg';
    var C = {
        s1: '#2a78d6', s2: '#eb6834', s3: '#1baf7a', muted: '#898781', text: '#52514e',
        grid: '#e1e0d9', axis: '#c3c2b7', ramp: ['#86b6ef', '#3987e5', '#1c5cab', '#0d366b']
    };

    function el(name, attrs, parent) {
        var node = document.createElementNS(NS, name);
        for (var k in attrs) if (attrs.hasOwnProperty(k)) node.setAttribute(k, attrs[k]);
        if (parent) parent.appendChild(node);
        return node;
    }

    function text(parent, x, y, value, attrs) {
        var t = el('text', attrs || {}, parent);
        t.setAttribute('x', x);
        t.setAttribute('y', y);
        t.textContent = value;
        return t;
    }

    function svgFor(container, height) {
        while (container.firstChild) container.removeChild(container.firstChild);
        var width = Math.max(260, container.clientWidth);
        var svg = el('svg', { width: width, height: height, viewBox: '0 0 ' + width + ' ' + height, role: 'img' }, container);
        svg.setAttribute('aria-label', container.getAttribute('data-label') || 'chart');
        return { svg: svg, width: width, height: height };
    }

    // One shared tooltip.
    var tip = document.createElement('div');
    tip.className = 'ph-viz-tip';
    tip.setAttribute('role', 'status');
    document.addEventListener('DOMContentLoaded', function () { document.body.appendChild(tip); });

    function showTip(evt, lines) {
        while (tip.firstChild) tip.removeChild(tip.firstChild);
        for (var i = 0; i < lines.length; i++) {
            var row = document.createElement('div');
            if (lines[i].color) {
                var sw = document.createElement('span');
                sw.className = 'ph-viz-swatch';
                sw.style.background = lines[i].color;
                row.appendChild(sw);
            }
            var label = document.createElement('span');
            label.textContent = lines[i].label;
            row.appendChild(label);
            if (lines[i].value !== undefined) {
                var v = document.createElement('strong');
                v.textContent = ' ' + lines[i].value;
                row.appendChild(v);
            }
            if (i === 0 && !lines[i].color) row.className = 'ph-viz-tip-title';
            tip.appendChild(row);
        }
        tip.style.display = 'block';
        var x = evt.clientX + 14, y = evt.clientY + 14;
        var w = tip.offsetWidth, h = tip.offsetHeight;
        if (x + w > window.innerWidth - 8) x = evt.clientX - w - 14;
        if (y + h > window.innerHeight - 8) y = evt.clientY - h - 14;
        tip.style.left = x + 'px';
        tip.style.top = y + 'px';
    }

    function hideTip() { tip.style.display = 'none'; }

    function niceMax(max) {
        if (max <= 0) return 1;
        var p = Math.pow(10, Math.floor(Math.log(max) / Math.LN10));
        var steps = [1, 2, 2.5, 5, 10];
        for (var i = 0; i < steps.length; i++) if (steps[i] * p >= max) return steps[i] * p;
        return 10 * p;
    }

    /** Bar with only the data end rounded (r = 4), anchored to the baseline. */
    function barPath(x, y, w, h, horizontal) {
        var r = Math.min(4, horizontal ? h / 2 : w / 2, horizontal ? w : h);
        if (r <= 0 || w <= 0 || h <= 0) return 'M0 0';
        if (horizontal)
            return 'M' + x + ' ' + y + 'H' + (x + w - r) + 'Q' + (x + w) + ' ' + y + ' ' + (x + w) + ' ' + (y + r)
                + 'V' + (y + h - r) + 'Q' + (x + w) + ' ' + (y + h) + ' ' + (x + w - r) + ' ' + (y + h) + 'H' + x + 'Z';
        return 'M' + x + ' ' + (y + h) + 'V' + (y + r) + 'Q' + x + ' ' + y + ' ' + (x + r) + ' ' + y
            + 'H' + (x + w - r) + 'Q' + (x + w) + ' ' + y + ' ' + (x + w) + ' ' + (y + r) + 'V' + (y + h) + 'Z';
    }

    // ---------------------------------------------------------------- line chart (trend)
    function line(container, rows, series) {
        var box = svgFor(container, 240), svg = box.svg;
        var m = { l: 40, r: 70, t: 12, b: 28 }, W = box.width - m.l - m.r, H = box.height - m.t - m.b;
        var max = 0;
        rows.forEach(function (r) { series.forEach(function (s) { max = Math.max(max, r[s.index]); }); });
        max = niceMax(max);
        var x = function (i) { return m.l + (rows.length < 2 ? W / 2 : i * W / (rows.length - 1)); };
        var y = function (v) { return m.t + H - v / max * H; };
        for (var g = 0; g <= 4; g++) {
            var gy = m.t + H - g * H / 4;
            el('line', { x1: m.l, x2: m.l + W, y1: gy, y2: gy, stroke: g === 0 ? C.axis : C.grid, 'stroke-width': 1 }, svg);
            text(svg, m.l - 6, gy + 4, Math.round(max * g / 4), { 'text-anchor': 'end', class: 'ph-viz-tick' });
        }
        var every = Math.max(1, Math.ceil(rows.length / Math.max(2, Math.floor(W / 70))));
        rows.forEach(function (r, i) {
            if (i % every === 0 || i === rows.length - 1)
                text(svg, x(i), m.t + H + 18, r[0], { 'text-anchor': 'middle', class: 'ph-viz-tick' });
        });
        series.forEach(function (s) {
            var d = rows.map(function (r, i) { return (i ? 'L' : 'M') + x(i) + ' ' + y(r[s.index]); }).join('');
            el('path', { d: d, fill: 'none', stroke: s.color, 'stroke-width': 2, 'stroke-linejoin': 'round', 'stroke-linecap': 'round' }, svg);
            if (rows.length === 1) el('circle', { cx: x(0), cy: y(rows[0][s.index]), r: 4, fill: s.color }, svg);
            var last = rows[rows.length - 1];
            if (last) text(svg, x(rows.length - 1) + 8, y(last[s.index]) + 4, s.name + ' ' + last[s.index], { class: 'ph-viz-label' });
        });
        // crosshair + tooltip
        var cross = el('line', { y1: m.t, y2: m.t + H, stroke: C.axis, 'stroke-width': 1, visibility: 'hidden' }, svg);
        var dots = series.map(function (s) {
            return el('circle', { r: 4, fill: s.color, stroke: '#fff', 'stroke-width': 2, visibility: 'hidden' }, svg);
        });
        var hit = el('rect', { x: m.l, y: m.t, width: W, height: H, fill: 'transparent' }, svg);
        hit.addEventListener('mousemove', function (evt) {
            var rect = svg.getBoundingClientRect();
            var px = evt.clientX - rect.left;
            var i = rows.length < 2 ? 0 : Math.round((px - m.l) / W * (rows.length - 1));
            i = Math.max(0, Math.min(rows.length - 1, i));
            cross.setAttribute('x1', x(i)); cross.setAttribute('x2', x(i)); cross.setAttribute('visibility', 'visible');
            series.forEach(function (s, k) {
                dots[k].setAttribute('cx', x(i)); dots[k].setAttribute('cy', y(rows[i][s.index]));
                dots[k].setAttribute('visibility', 'visible');
            });
            showTip(evt, [{ label: rows[i][0] }].concat(series.map(function (s) {
                return { label: s.name, value: rows[i][s.index], color: s.color };
            })));
        });
        hit.addEventListener('mouseleave', function () {
            hideTip(); cross.setAttribute('visibility', 'hidden');
            dots.forEach(function (d) { d.setAttribute('visibility', 'hidden'); });
        });
    }

    // ---------------------------------------------------------------- ranked horizontal bars
    function bars(container, rows, opts) {
        opts = opts || {};
        var rowH = 26, labelW = Math.min(180, Math.max(90, container.clientWidth * 0.34));
        var box = svgFor(container, Math.max(40, rows.length * rowH + 8)), svg = box.svg;
        var W = box.width - labelW - 56, max = 0;
        rows.forEach(function (r) { max = Math.max(max, r[1]); });
        max = max || 1;
        rows.forEach(function (r, i) {
            var y = 4 + i * rowH, w = Math.max(2, r[1] / max * W);
            var name = String(r[0]);
            var label = text(svg, labelW - 8, y + 15, name.length > 26 ? name.substring(0, 25) + '…' : name,
                { 'text-anchor': 'end', class: 'ph-viz-cat' });
            var color = typeof opts.color === 'function' ? opts.color(r, i) : (opts.color || C.s1);
            el('path', { d: barPath(labelW, y + 4, w, rowH - 10, true), fill: color }, svg);
            text(svg, labelW + w + 6, y + 15, (opts.format ? opts.format(r) : r[1]), { class: 'ph-viz-label' });
            var hit = el('rect', { x: 0, y: y, width: box.width, height: rowH, fill: 'transparent' }, svg);
            hit.addEventListener('mousemove', function (evt) {
                showTip(evt, opts.tip ? opts.tip(r) : [{ label: name }, { label: opts.unit || 'Tests', value: r[1], color: color }]);
            });
            hit.addEventListener('mouseleave', hideTip);
            label.setAttribute('pointer-events', 'none');
        });
    }

    // ---------------------------------------------------------------- columns (hour of day)
    function columns(container, values, labels, color) {
        var box = svgFor(container, 200), svg = box.svg;
        var m = { l: 34, r: 8, t: 10, b: 26 }, W = box.width - m.l - m.r, H = box.height - m.t - m.b;
        var max = niceMax(Math.max.apply(null, values.concat([0])));
        for (var g = 0; g <= 4; g++) {
            var gy = m.t + H - g * H / 4;
            el('line', { x1: m.l, x2: m.l + W, y1: gy, y2: gy, stroke: g === 0 ? C.axis : C.grid }, svg);
            text(svg, m.l - 6, gy + 4, Math.round(max * g / 4), { 'text-anchor': 'end', class: 'ph-viz-tick' });
        }
        var slot = W / values.length, bw = Math.max(3, slot - 2);
        values.forEach(function (v, i) {
            var h = v / max * H, x = m.l + i * slot + 1;
            if (v > 0) el('path', { d: barPath(x, m.t + H - h, bw, h, false), fill: color }, svg);
            if (i % 3 === 0) text(svg, x + bw / 2, m.t + H + 17, labels[i], { 'text-anchor': 'middle', class: 'ph-viz-tick' });
            var hit = el('rect', { x: m.l + i * slot, y: m.t, width: slot, height: H, fill: 'transparent' }, svg);
            hit.addEventListener('mousemove', function (evt) {
                showTip(evt, [{ label: labels[i] + ':00 - ' + labels[i] + ':59' }, { label: 'Requests', value: v, color: color }]);
            });
            hit.addEventListener('mouseleave', hideTip);
        });
    }

    // ---------------------------------------------------------------- tall segmented bar (status split)
    function segmented(container, parts) {
        var total = 0;
        parts.forEach(function (p) { total += p.value; });
        var box = svgFor(container, 56), svg = box.svg, x = 0, gap = 2;
        var visible = parts.filter(function (p) { return p.value > 0; });
        var usable = box.width - gap * Math.max(0, visible.length - 1);
        visible.forEach(function (p, i) {
            var w = total ? p.value / total * usable : 0;
            var seg = el('rect', { x: x, y: 4, width: Math.max(1, w), height: 48, rx: 4, fill: p.color }, svg);
            var pct = Math.round(p.value / total * 100) + '%';
            if (w > 44) text(svg, x + 8, 33, pct, { class: 'ph-viz-onfill', fill: p.ink || '#fff' });
            seg.addEventListener('mousemove', function (evt) {
                showTip(evt, [{ label: p.label, value: p.value + ' (' + pct + ')', color: p.color }]);
            });
            seg.addEventListener('mouseleave', hideTip);
            x += w + gap;
        });
        if (!total) text(svg, 0, 30, 'No tests in this period', { class: 'ph-viz-tick' });
    }

    // ---------------------------------------------------------------- meter list (% within target TAT)
    function duration(hours) {
        var m = Math.round(hours * 60);
        if (m < 60) return m + ' min';
        return Math.floor(m / 60) + ' h' + (m % 60 ? ' ' + (m % 60) + ' min' : '');
    }

    function meters(container, rows) {
        while (container.firstChild) container.removeChild(container.firstChild);
        rows.forEach(function (r) {
            var row = document.createElement('div');
            row.className = 'ph-meter';
            var name = document.createElement('span');
            name.className = 'ph-meter-name';
            name.textContent = r[0];
            var track = document.createElement('span');
            track.className = 'ph-meter-track';
            var fill = document.createElement('span');
            fill.className = 'ph-meter-fill';
            fill.style.width = Math.max(0, Math.min(100, r[4])) + '%';
            track.appendChild(fill);
            var fig = document.createElement('span');
            fig.className = 'ph-meter-figure';
            fig.textContent = Math.round(r[4]) + '%';
            row.appendChild(name); row.appendChild(track); row.appendChild(fig);
            row.title = r[0] + ': average ' + duration(r[2]) + ', target ' + duration(r[3]) + ', '
                + Math.round(r[4]) + '% of ' + r[1] + ' tests within target';
            container.appendChild(row);
        });
        if (!rows.length) container.textContent = 'No answered tests in this period.';
    }

    function render(data) {
        if (!data) return;
        var q = function (id) { return document.getElementById(id); };
        if (q('chartTrend')) line(q('chartTrend'), data.daily, [
            { index: 1, name: 'Requested', color: C.s1 },
            { index: 2, name: 'Answered', color: C.s2 }]);
        if (q('chartStatus')) segmented(q('chartStatus'), [
            { label: 'Answered', value: data.status[0], color: C.s1 },
            { label: 'Pending', value: data.status[1], color: C.s2 },
            { label: 'Cancelled', value: data.status[2], color: C.s3 }]);
        if (q('chartWard')) bars(q('chartWard'), data.byWard);
        if (q('chartDepartment')) bars(q('chartDepartment'), data.byDepartment);
        if (q('chartTests')) bars(q('chartTests'), data.topTests, {
            tip: function (r) {
                return [{ label: r[0] }, { label: 'Requested', value: r[1], color: C.s1 },
                    { label: 'Answered', value: r[2] }, { label: 'Pending', value: r[3] }];
            }
        });
        if (q('chartAge')) {
            var names = ['Not received', 'Within target', 'Past target', 'Past 2\u00d7 target'];
            bars(q('chartAge'), data.pendingAge.map(function (v, i) { return [names[i], v]; }), {
                color: function (r, i) { return C.ramp[i]; }, unit: 'Pending tests'
            });
        }
        if (q('chartHourly')) {
            var hours = [];
            for (var h = 0; h < 24; h++) hours.push((h < 10 ? '0' : '') + h);
            columns(q('chartHourly'), data.hourly, hours, C.s1);
        }
        if (q('chartTat')) meters(q('chartTat'), data.tatByTest);
    }

    window.phLabDashboard = function (data) {
        var draw = function () { render(data); };
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', draw); else draw();
        var timer = null;
        window.addEventListener('resize', function () { clearTimeout(timer); timer = setTimeout(draw, 150); });
    };
})();
