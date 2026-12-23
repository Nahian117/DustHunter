// Dust Hunter dashboard
// asks the server for the robot status every second and shows it

var stateNames = {
    IDLE: "ready",
    CHECKING: "checking the air",
    SCANNING: "scanning the room",
    CLEANING: "cleaning",
    VERIFYING: "checking the result",
    GOING_HOME: "going home"
};

var movingSlider = false;   // true while the user is moving the slider

function get(id) {
    return document.getElementById(id);
}

function timeText(seconds) {
    var date = new Date(seconds * 1000);
    return date.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

// ---------- send something to the server ----------

async function send(url) {
    try {
        var response = await fetch(url, { method: "POST" });
        var answer = await response.json();
        if (response.ok) {
            get("message").textContent = "";
            return true;
        }
        get("message").textContent = answer.detail;
    } catch (error) {
        get("message").textContent = "Not sent. The website server is not reachable.";
    }
    return false;
}

document.querySelectorAll("[data-command]").forEach(function (button) {
    button.onclick = async function () {
        var ok = await send("/api/command?name=" + button.dataset.command);
        if (ok) {
            get("message").textContent = button.textContent + " sent";
        }
        loadStatus();
    };
});

get("autoMode").onchange = async function () {
    await send("/api/auto?on=" + this.checked);
    loadStatus();
};

get("threshold").oninput = function () {
    movingSlider = true;
    get("thresholdValue").textContent = this.value;
};

get("threshold").onchange = async function () {
    await send("/api/threshold?value=" + this.value);
    movingSlider = false;
    loadStatus();
};

get("dismissButton").onclick = async function () {
    await send("/api/alert/dismiss");
    loadStatus();
};

// ---------- show the status ----------

async function loadStatus() {
    try {
        var response = await fetch("/api/status", { signal: AbortSignal.timeout(4000) });
        showStatus(await response.json());
    } catch (error) {
        showConnection(false, "Server not reachable");
        lockButtons(true);
        get("state").textContent = "offline";
        get("room").className = "room";
    }
}

function showConnection(online, text) {
    get("connection").textContent = text;
    get("connection").className = online ? "connection online" : "connection";
}

function lockButtons(lock) {
    // STOP is never locked
    document.querySelectorAll(".command").forEach(function (button) {
        button.disabled = lock;
    });
}

function showStatus(data) {
    // connection and robot state
    showConnection(data.online, data.online ? "Robot connected" : "Robot offline");
    lockButtons(!data.online || data.busy);
    get("state").textContent = data.online ? (stateNames[data.state] || data.state) : "offline";
    get("room").className = data.online ? "room " + data.state.toLowerCase() : "room";

    // alert
    get("alertBox").hidden = data.alert == "";
    if (get("alertText").textContent != data.alert) {
        get("alertText").textContent = data.alert;
    }

    // air quality
    if (data.last_reading) {
        var last = data.last_reading;
        get("level").textContent = last.level;
        get("dust").textContent = last.dust;
        get("readingTime").textContent = "Measured at " + timeText(last.time);
        get("air").className = "air " + last.level.toLowerCase().replace(" ", "-");
        showSpecks(last.dust);
    }

    // settings
    get("autoMode").checked = data.auto_mode;
    if (!data.auto_mode) {
        get("autoText").textContent = "Off. The robot waits for your buttons.";
    } else if (!data.online) {
        get("autoText").textContent = "On. Checks start when the robot connects.";
    } else {
        var minutes = Math.floor(data.next_check / 60);
        var seconds = String(data.next_check % 60).padStart(2, "0");
        get("autoText").textContent = "Next check in " + minutes + ":" + seconds
            + ". High readings: " + data.high_count + " of 3.";
    }
    if (!movingSlider) {
        get("threshold").value = data.threshold;
        get("thresholdValue").textContent = data.threshold;
    }

    drawGraph(data.readings, data.threshold);
}

// ---------- dust specks around the robot ----------

for (var i = 0; i < 100; i++) {
    var speck = document.createElement("i");
    speck.className = "speck";
    speck.style.left = Math.random() * 96 + "%";
    speck.style.top = Math.random() * 96 + "%";
    speck.hidden = true;
    get("room").appendChild(speck);
}

function showSpecks(dust) {
    document.querySelectorAll(".speck").forEach(function (speck, number) {
        speck.hidden = number >= dust;
    });
}

// ---------- graph ----------

var oldGraph = "";

function drawGraph(readings, threshold) {
    // draw again only when something changed
    var newGraph = JSON.stringify([readings, threshold]);
    if (newGraph == oldGraph) {
        return;
    }
    oldGraph = newGraph;
    get("pointText").textContent = "Last 2 hours";

    if (readings.length == 0) {
        get("graph").innerHTML = "<p class='empty'>No readings in the last 2 hours</p>";
        return;
    }

    // the drawing area is x: 30 to 390 and y: 10 to 180
    var first = readings[0].time;
    var last = readings[readings.length - 1].time;
    var total = Math.max(last - first, 60);

    function getX(time) { return 30 + (time - first) / total * 350; }
    function getY(dust) { return 180 - dust * 1.7; }

    var svg = "<svg viewBox='0 0 400 205' role='img' aria-label='Dust index over time'>";

    // lines and numbers on the left
    for (var n = 0; n <= 100; n += 25) {
        svg += "<line x1='30' x2='390' y1='" + getY(n) + "' y2='" + getY(n) + "' stroke='#dfe9e7'/>";
        svg += "<text x='24' y='" + (getY(n) + 4) + "' text-anchor='end'>" + n + "</text>";
    }

    // time at the bottom
    svg += "<text x='30' y='200'>" + timeText(first) + "</text>";
    svg += "<text x='390' y='200' text-anchor='end'>" + timeText(first + total) + "</text>";

    // threshold line
    svg += "<line x1='30' x2='390' y1='" + getY(threshold) + "' y2='" + getY(threshold)
        + "' stroke='#b93526' stroke-dasharray='5 4'/>";
    svg += "<text x='34' y='" + (getY(threshold) - 5) + "'>Threshold " + threshold + "</text>";

    // dust line
    var points = "";
    readings.forEach(function (r) {
        points += getX(r.time) + "," + getY(r.dust) + " ";
    });
    svg += "<polyline points='" + points + "' fill='none' stroke='#1f5c57' stroke-width='2'/>";

    // dots, with a bigger invisible circle that is easy to touch
    readings.forEach(function (r) {
        var place = "cx='" + getX(r.time) + "' cy='" + getY(r.dust) + "'";
        svg += "<circle " + place + " r='4' fill='#1f5c57' stroke='white'/>";
        svg += "<circle " + place + " r='11' fill='transparent' class='dot'/>";
    });

    get("graph").innerHTML = svg + "</svg>";

    // touch a dot to read its value
    document.querySelectorAll(".dot").forEach(function (dot, number) {
        dot.onclick = dot.onmouseenter = function () {
            var r = readings[number];
            get("pointText").textContent = timeText(r.time) + ": dust " + r.dust;
        };
    });
}

// ---------- start ----------

async function start() {
    await loadStatus();
    setTimeout(start, 1000);
}

start();
