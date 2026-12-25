import QtQuick
import QtQuick.Controls
import QtQuick.Dialogs
import QtQuick.Layouts

ApplicationWindow {
    id: win
    visible: true
    width: 1120
    height: 760
    title: "TalentMatch AI — Cross-Platform QML Desktop"
    color: "#0c111b"

    property string backendUrl: "http://localhost:8080"
    property string statusText: "Connecting to " + backendUrl + "..."
    property string sessionId: ""
    property string jdSummary: ""
    property string rankDeltaText: ""
    property string activeTab: "screening"
    property int corpusCount: 0
    property var selectedFileUrls: []
    property var resumeFeed: []
    property var candidates: []
    property var traces: []
    property bool busy: false

    function fileNameFromUrl(urlStr) {
        var idx = urlStr.lastIndexOf("/")
        return idx >= 0 ? decodeURIComponent(urlStr.substring(idx + 1)) : urlStr
    }

    function readErrorMessage(xhr) {
        try {
            var body = JSON.parse(xhr.responseText)
            return body.detail || body.message || body.title || ("HTTP " + xhr.status)
        } catch (e) {
            return xhr.status > 0 ? ("HTTP " + xhr.status) : "Backend unreachable"
        }
    }

    function refreshResumes() {
        var xhr = new XMLHttpRequest()
        xhr.open("GET", backendUrl + "/api/resumes")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                try {
                    var list = JSON.parse(xhr.responseText)
                    var items = []
                    for (var i = 0; i < list.length; i++) {
                        var r = list[i]
                        var skillText = (r.skills && r.skills.length > 0) ? r.skills.join(", ") : "No normalized skills"
                        var yrs = (typeof r.totalExperience === "number") ? r.totalExperience.toFixed(1) : "0.0"
                        items.push({
                            id: r.id || "",
                            name: r.name || "Unnamed Candidate",
                            info: yrs + " yrs · " + skillText
                        })
                    }
                    win.resumeFeed = items
                    win.corpusCount = items.length
                    win.statusText = "Connected · " + items.length + " indexed resume(s)"
                } catch (e) {
                    win.statusText = "Failed to parse resume list: " + e
                }
            } else {
                win.statusText = "Backend offline (" + readErrorMessage(xhr) + ")"
            }
        }
        xhr.send()
    }

    function refreshTraces() {
        if (!win.sessionId || win.sessionId.length === 0) {
            win.traces = []
            return
        }
        var xhr = new XMLHttpRequest()
        xhr.open("GET", backendUrl + "/api/sessions/" + encodeURIComponent(win.sessionId) + "/trace")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                try {
                    win.traces = JSON.parse(xhr.responseText)
                } catch (e) {
                    win.statusText = "Failed to parse trace records: " + e
                }
            } else {
                win.statusText = "Trace fetch failed: " + readErrorMessage(xhr)
            }
        }
        xhr.send()
    }

    function applyEvaluations(report) {
        if (!report) {
            win.candidates = []
            win.jdSummary = ""
            win.rankDeltaText = ""
            return
        }
        win.jdSummary = report.jdSummary || ""
        win.rankDeltaText = report.rankDeltaExplanation || ""
        if (typeof report.totalScreened === "number") {
            win.corpusCount = report.totalScreened
        }
        var evals = report.evaluations || []
        var mapped = []
        for (var i = 0; i < evals.length; i++) {
            var e = evals[i]
            var citations = e.citations || []
            var quote = citations.length > 0 ? (citations[0].exactQuote || "") : ""
            var verified = citations.length > 0 ? Boolean(citations[0].verified) : false
            mapped.push({
                id: e.candidateId || "",
                name: e.candidateName || e.candidateId || "Candidate",
                decision: e.recommendation || "BORDERLINE",
                score: (typeof e.weightedScore === "number") ? e.weightedScore.toFixed(3) : "0.000",
                rawScore: (typeof e.weightedScore === "number") ? e.weightedScore : 0,
                mustHaveRatio: (typeof e.mustHaveMatchRatio === "number") ? e.mustHaveMatchRatio : 0,
                niceToHaveRatio: (typeof e.niceToHaveMatchRatio === "number") ? e.niceToHaveMatchRatio : 0,
                rawYears: (typeof e.yearsOfExperience === "number") ? e.yearsOfExperience : 0,
                mustHave: Math.round(((typeof e.mustHaveMatchRatio === "number") ? e.mustHaveMatchRatio : 0) * 100) + "%",
                exp: ((typeof e.yearsOfExperience === "number") ? e.yearsOfExperience.toFixed(1) : "0.0") + " yrs",
                quote: quote,
                quoteVerified: verified
            })
        }
        win.candidates = mapped
    }

    function buildComparisonSummary() {
        if (win.candidates.length < 2) {
            return "Run a screening session that evaluates at least 2 candidates to inspect pairwise score differences."
        }
        var a = win.candidates[0]
        var b = win.candidates[1]
        var net = a.rawScore - b.rawScore
        var mustDiff = 0.60 * (a.mustHaveRatio - b.mustHaveRatio)
        var niceDiff = 0.25 * (a.niceToHaveRatio - b.niceToHaveRatio)
        var expDiff = net - mustDiff - niceDiff
        var fmt = function(v) { return (v >= 0 ? "+" : "") + v.toFixed(3) }
        return a.name + " (" + a.score + ") vs " + b.name + " (" + b.score + "): Net " + fmt(net)
            + "\n• Must-have contribution (weight 0.60): " + fmt(mustDiff) + " (" + a.mustHave + " vs " + b.mustHave + ")"
            + "\n• Nice-to-have contribution (weight 0.25): " + fmt(niceDiff)
            + "\n• Experience contribution (weight 0.15): " + fmt(expDiff) + " (" + a.exp + " vs " + b.exp + ")"
    }

    function runScreening(jdText) {
        if (jdText.trim().length < 20) {
            win.statusText = "Enter at least 20 characters including role, skills, and experience."
            return
        }
        win.busy = true
        win.statusText = "Running screening on " + backendUrl + "/api/sessions..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/sessions")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            win.busy = false
            if (xhr.status >= 200 && xhr.status < 300) {
                try {
                    var data = JSON.parse(xhr.responseText)
                    win.sessionId = data.sessionId || win.sessionId
                    win.applyEvaluations(data.report)
                    win.refreshTraces()
                    win.statusText = "Screening complete · session " + win.sessionId
                } catch (e) {
                    win.statusText = "Failed to parse screening response: " + e
                }
            } else {
                win.statusText = "Screening failed: " + readErrorMessage(xhr)
            }
        }
        xhr.send(JSON.stringify({ jdText: jdText.trim() }))
    }

    function uploadSelectedResumes() {
        if (selectedFileUrls.length === 0) {
            statusText = "Pick at least one .pdf, .docx, .txt, or .md file first."
            return
        }
        win.busy = true
        statusText = "Uploading " + selectedFileUrls.length + " resume(s)..."
        resumeUploader.uploadFiles(backendUrl, selectedFileUrls)
    }

    function submitTextResume(name, content) {
        if (name.trim().length < 2 || content.trim().length < 20) {
            statusText = "Enter a candidate name (2+ chars) and at least 20 characters of resume text."
            return
        }
        win.busy = true
        statusText = "Sending text resume to " + backendUrl + "/api/resumes/text..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/resumes/text")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            win.busy = false
            if (xhr.status >= 200 && xhr.status < 300) {
                try {
                    var report = JSON.parse(xhr.responseText)
                    win.statusText = "Ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                    pasteNameField.text = ""
                    pasteContentArea.text = ""
                    win.refreshResumes()
                } catch (e) {
                    win.statusText = "Failed to parse ingestion report: " + e
                }
            } else {
                win.statusText = "Text ingestion failed: " + readErrorMessage(xhr)
            }
        }
        xhr.send(JSON.stringify({ name: name.trim(), content: content.trim() }))
    }

    Component.onCompleted: win.refreshResumes()

    Connections {
        target: resumeUploader
        function onUploadFinished(success, message) {
            win.busy = false
            if (success) {
                try {
                    var report = JSON.parse(message)
                    win.statusText = "Ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                    win.refreshResumes()
                } catch (e) {
                    win.statusText = "Upload succeeded but failed to parse report: " + e
                }
            } else {
                win.statusText = "Upload failed: " + message
            }
            win.selectedFileUrls = []
        }
    }

    FileDialog {
        id: resumeFileDialog
        title: "Select Resume Files"
        fileMode: FileDialog.OpenFiles
        nameFilters: ["Resumes (*.pdf *.docx *.txt *.md)", "All files (*)"]
        onAccepted: {
            var urls = []
            for (var i = 0; i < selectedFiles.length; i++) {
                urls.push(selectedFiles[i].toString())
            }
            win.selectedFileUrls = urls
            win.statusText = urls.length + " file(s) selected — click Upload & Index."
        }
    }

    header: ToolBar {
        background: Rectangle { color: "#131b2b"; border.color: "#28354d" }
        RowLayout {
            anchors.fill: parent
            anchors.leftMargin: 16
            anchors.rightMargin: 16
            spacing: 12

            Text {
                text: "TalentMatch AI"
                color: "#e8eef9"
                font.pixelSize: 18
                font.bold: true
            }
            Button {
                text: "Screening"
                highlighted: activeTab === "screening"
                onClicked: activeTab = "screening"
            }
            Button {
                text: "Resumes (" + win.corpusCount + ")"
                highlighted: activeTab === "resumes"
                onClicked: {
                    activeTab = "resumes"
                    win.refreshResumes()
                }
            }
            Button {
                text: "Compare"
                highlighted: activeTab === "compare"
                onClicked: activeTab = "compare"
            }
            Button {
                text: "Traces (" + win.traces.length + ")"
                highlighted: activeTab === "traces"
                onClicked: {
                    activeTab = "traces"
                    win.refreshTraces()
                }
            }
            Item { Layout.fillWidth: true }
            Text {
                text: statusText
                color: "#9fb0cc"
                font.pixelSize: 12
                elide: Text.ElideRight
                Layout.maximumWidth: 380
            }
        }
    }

    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 20
        spacing: 16

        // Tab 1: Screening Workspace
        ColumnLayout {
            visible: activeTab === "screening"
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 12

            Rectangle {
                Layout.fillWidth: true
                height: 156
                radius: 10
                color: "#131b2b"
                border.color: "#28354d"

                ColumnLayout {
                    anchors.fill: parent
                    anchors.margins: 14
                    spacing: 10
                    RowLayout {
                        Layout.fillWidth: true
                        Text { text: "Job Description"; color: "#e8eef9"; font.bold: true; font.pixelSize: 14 }
                        Item { Layout.fillWidth: true }
                        Button {
                            text: "Browse Resumes..."
                            enabled: !win.busy
                            onClicked: resumeFileDialog.open()
                        }
                        Button {
                            text: win.selectedFileUrls.length > 0
                                  ? "Upload (" + win.selectedFileUrls.length + ")"
                                  : "Upload & Index"
                            enabled: !win.busy && win.selectedFileUrls.length > 0
                            highlighted: win.selectedFileUrls.length > 0
                            onClicked: win.uploadSelectedResumes()
                        }
                    }
                    RowLayout {
                        Layout.fillWidth: true
                        spacing: 10
                        TextField {
                            id: jdField
                            Layout.fillWidth: true
                            placeholderText: "Paste role title, required skills, nice-to-have skills, and minimum years of experience..."
                            color: "#e8eef9"
                            placeholderTextColor: "#6d809f"
                            background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                        }
                        Button {
                            text: "Run Screening"
                            enabled: !win.busy
                            highlighted: jdField.text.trim().length >= 20
                            onClicked: win.runScreening(jdField.text)
                        }
                    }
                    Text {
                        text: win.jdSummary.length > 0
                              ? "Session: " + win.sessionId + " · " + win.jdSummary + " · Corpus: " + win.corpusCount
                              : "Indexed resumes: " + win.corpusCount + " · Backend: " + win.backendUrl
                        color: "#9fb0cc"
                        font.pixelSize: 12
                        elide: Text.ElideRight
                        Layout.fillWidth: true
                    }
                }
            }

            Rectangle {
                visible: win.candidates.length === 0
                Layout.fillWidth: true
                Layout.fillHeight: true
                radius: 10
                color: "#131b2b"
                border.color: "#28354d"
                ColumnLayout {
                    anchors.centerIn: parent
                    spacing: 8
                    Text {
                        text: "No candidates evaluated yet."
                        color: "#e8eef9"
                        font.bold: true
                        font.pixelSize: 16
                        Layout.alignment: Qt.AlignHCenter
                    }
                    Text {
                        text: "Upload resumes (.pdf, .docx, .txt, .md), enter a job description, and click Run Screening."
                        color: "#9fb0cc"
                        font.pixelSize: 13
                        Layout.alignment: Qt.AlignHCenter
                    }
                }
            }

            ListView {
                visible: win.candidates.length > 0
                Layout.fillWidth: true
                Layout.fillHeight: true
                spacing: 10
                clip: true
                model: win.candidates
                delegate: Rectangle {
                    width: ListView.view.width
                    height: 102
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 14
                        spacing: 6
                        RowLayout {
                            Layout.fillWidth: true
                            Text {
                                text: "#" + (index + 1) + "  " + modelData.name
                                color: "#e8eef9"
                                font.bold: true
                                font.pixelSize: 16
                            }
                            Item { Layout.fillWidth: true }
                            Rectangle {
                                width: 104; height: 24; radius: 12
                                color: modelData.decision === "HIRE" ? "#103224" : (modelData.decision === "BORDERLINE" ? "#3b2a0d" : "#3c161d")
                                Text {
                                    anchors.centerIn: parent
                                    text: modelData.decision
                                    color: modelData.decision === "HIRE" ? "#6ee7b7" : (modelData.decision === "BORDERLINE" ? "#fcd34d" : "#fda4af")
                                    font.bold: true; font.pixelSize: 11
                                }
                            }
                        }
                        Text {
                            text: "Score: " + modelData.score + "   ·   Must-Have: " + modelData.mustHave + "   ·   Experience: " + modelData.exp
                            color: "#9fb0cc"; font.pixelSize: 13
                        }
                        Text {
                            text: modelData.quote.length > 0
                                  ? ((modelData.quoteVerified ? "[VERIFIED] " : "[UNVERIFIED] ") + "\"" + modelData.quote + "\"")
                                  : "No citation returned."
                            color: modelData.quoteVerified ? "#c8d6ef" : "#fda4af"
                            font.pixelSize: 12
                            font.italic: true
                            elide: Text.ElideRight
                            Layout.fillWidth: true
                        }
                    }
                }
            }
        }

        // Tab 2: Resumes (FileDialog + Paste Text)
        ColumnLayout {
            visible: activeTab === "resumes"
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 12

            RowLayout {
                Layout.fillWidth: true
                spacing: 12

                Rectangle {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 220
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 16
                        spacing: 10

                        Text { text: "Upload Resume Files (.pdf, .docx, .txt, .md)"; color: "#e8eef9"; font.bold: true; font.pixelSize: 15 }
                        Text {
                            text: win.selectedFileUrls.length === 0
                                  ? "Select local resume files to upload to " + win.backendUrl + "/api/resumes/upload."
                                  : win.selectedFileUrls.length + " file(s) ready: " + win.selectedFileUrls.map(win.fileNameFromUrl).join(", ")
                            color: "#9fb0cc"
                            font.pixelSize: 12
                            wrapMode: Text.WordWrap
                            Layout.fillWidth: true
                        }
                        Item { Layout.fillHeight: true }
                        RowLayout {
                            spacing: 10
                            Button {
                                text: "Browse Files..."
                                enabled: !win.busy
                                onClicked: resumeFileDialog.open()
                            }
                            Button {
                                text: "Upload & Index"
                                highlighted: win.selectedFileUrls.length > 0
                                enabled: !win.busy && win.selectedFileUrls.length > 0
                                onClicked: win.uploadSelectedResumes()
                            }
                            Button {
                                text: "Refresh"
                                enabled: !win.busy
                                onClicked: win.refreshResumes()
                            }
                        }
                    }
                }

                Rectangle {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 220
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 16
                        spacing: 8

                        Text { text: "Paste Resume Text"; color: "#e8eef9"; font.bold: true; font.pixelSize: 15 }
                        TextField {
                            id: pasteNameField
                            Layout.fillWidth: true
                            placeholderText: "Enter candidate or file name"
                            placeholderTextColor: "#6d809f"
                            color: "#e8eef9"
                            background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                        }
                        ScrollView {
                            Layout.fillWidth: true
                            Layout.fillHeight: true
                            TextArea {
                                id: pasteContentArea
                                placeholderText: "Paste skills, experience, and projects..."
                                placeholderTextColor: "#6d809f"
                                color: "#e8eef9"
                                wrapMode: TextArea.Wrap
                                background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                            }
                        }
                        Button {
                            text: "Add Text Resume"
                            enabled: !win.busy
                            onClicked: win.submitTextResume(pasteNameField.text, pasteContentArea.text)
                        }
                    }
                }
            }

            Rectangle {
                Layout.fillWidth: true
                Layout.fillHeight: true
                radius: 10
                color: "#131b2b"
                border.color: "#28354d"

                ColumnLayout {
                    anchors.fill: parent
                    anchors.margins: 16
                    spacing: 8

                    Text {
                        text: "Indexed Resume Corpus (" + win.corpusCount + " total)"
                        color: "#e8eef9"
                        font.bold: true
                        font.pixelSize: 15
                    }
                    Text {
                        visible: win.resumeFeed.length === 0
                        text: "No resumes indexed yet. Upload files or paste resume text above."
                        color: "#9fb0cc"
                        font.pixelSize: 13
                    }
                    ListView {
                        visible: win.resumeFeed.length > 0
                        Layout.fillWidth: true
                        Layout.fillHeight: true
                        clip: true
                        spacing: 6
                        model: win.resumeFeed
                        delegate: Rectangle {
                            width: ListView.view.width
                            height: 44
                            radius: 6
                            color: "#0c111b"
                            border.color: "#28354d"
                            RowLayout {
                                anchors.fill: parent
                                anchors.leftMargin: 12
                                anchors.rightMargin: 12
                                Text { text: modelData.name; color: "#e8eef9"; font.bold: true; font.pixelSize: 13 }
                                Item { Layout.fillWidth: true }
                                Text { text: modelData.info; color: "#9fb0cc"; font.pixelSize: 12; elide: Text.ElideRight }
                            }
                        }
                    }
                }
            }
        }

        // Tab 3: Pairwise Compare
        Rectangle {
            visible: activeTab === "compare"
            Layout.fillWidth: true
            Layout.fillHeight: true
            radius: 10
            color: "#131b2b"
            border.color: "#28354d"

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 20
                spacing: 12
                Text {
                    text: win.candidates.length >= 2
                          ? ("Why did " + win.candidates[0].name + " rank higher than " + win.candidates[1].name + "?")
                          : "Pairwise Candidate Comparison"
                    color: "#e8eef9"
                    font.pixelSize: 18
                    font.bold: true
                }
                Text {
                    text: win.buildComparisonSummary()
                    color: "#c8d6ef"
                    font.pixelSize: 14
                    wrapMode: Text.WordWrap
                    Layout.fillWidth: true
                }
                Item { Layout.fillHeight: true }
            }
        }

        // Tab 4: Persistent Execution Traces
        Rectangle {
            visible: activeTab === "traces"
            Layout.fillWidth: true
            Layout.fillHeight: true
            radius: 10
            color: "#131b2b"
            border.color: "#28354d"

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 20
                spacing: 12
                RowLayout {
                    Layout.fillWidth: true
                    Text {
                        text: win.sessionId.length > 0
                              ? "Execution Traces · session " + win.sessionId
                              : "Execution Traces"
                        color: "#e8eef9"
                        font.pixelSize: 18
                        font.bold: true
                    }
                    Item { Layout.fillWidth: true }
                    Button {
                        text: "Refresh Traces"
                        enabled: win.sessionId.length > 0
                        onClicked: win.refreshTraces()
                    }
                }
                Text {
                    visible: win.traces.length === 0
                    text: win.sessionId.length === 0
                          ? "No active screening session yet. Run screening to load persisted audit traces."
                          : "No trace events recorded for this session."
                    color: "#9fb0cc"
                    font.pixelSize: 13
                }
                ListView {
                    visible: win.traces.length > 0
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    clip: true
                    spacing: 6
                    model: win.traces
                    delegate: Rectangle {
                        width: ListView.view.width
                        height: 52
                        radius: 6
                        color: "#0c111b"
                        border.color: "#28354d"
                        RowLayout {
                            anchors.fill: parent
                            anchors.leftMargin: 12
                            anchors.rightMargin: 12
                            spacing: 10
                            Text {
                                text: modelData.eventType || ""
                                color: modelData.eventType === "SECURITY_BLOCK" ? "#fda4af" : "#6ee7b7"
                                font.bold: true
                                font.pixelSize: 12
                                Layout.preferredWidth: 130
                            }
                            Text {
                                text: modelData.nodeName || ""
                                color: "#e8eef9"
                                font.pixelSize: 12
                                Layout.preferredWidth: 170
                                elide: Text.ElideRight
                            }
                            Text {
                                text: modelData.outputSummary || modelData.errorMessage || modelData.inputSummary || ""
                                color: "#9fb0cc"
                                font.pixelSize: 12
                                elide: Text.ElideRight
                                Layout.fillWidth: true
                            }
                            Text {
                                text: (modelData.durationMs || 0) + " ms"
                                color: "#9fb0cc"
                                font.pixelSize: 12
                            }
                        }
                    }
                }
            }
        }
    }
}
