import QtQuick 2.0
import QtMultimedia 5.9

FocusScope {
    id: root
    focus: true

    property int collectionIndex: 0
    property int gameIndex: 0
    property var collection: api.collections.get(collectionIndex)
    property int gameCount: collection ? collection.games.count : 0
    property int cols: 3
    property int perPage: 9
    property int page: Math.floor(gameIndex / perPage)
    property int pageCount: Math.max(1, Math.ceil(gameCount / perPage))

    function defaultCollection() {
        for (var i = 0; i < api.collections.count; i++)
            if (api.collections.get(i).shortName === "megadrive")
                return i;
        return 0;
    }

    function save() {
        api.memory.set("oneupCollection", collection.shortName);
        api.memory.set("oneupGame", gameIndex);
    }

    function restore() {
        var c = defaultCollection();
        var g = 0;
        if (api.memory.has("oneupCollection")) {
            var name = api.memory.get("oneupCollection");
            for (var i = 0; i < api.collections.count; i++)
                if (api.collections.get(i).shortName === name) {
                    c = i;
                    g = api.memory.get("oneupGame") || 0;
                }
        }
        collectionIndex = c;
        gameIndex = Math.max(0, Math.min(g, api.collections.get(c).games.count - 1));
    }

    function moveTo(i) {
        i = Math.max(0, Math.min(i, gameCount - 1));
        if (i !== gameIndex) {
            gameIndex = i;
            save();
        }
        sfxNav.play();
    }

    function moveH(dir) {
        var slot = gameIndex % perPage;
        var col = slot % cols;
        var row = Math.floor(slot / cols);
        if ((dir > 0 && col < cols - 1) || (dir < 0 && col > 0)) {
            if (gameIndex + dir < gameCount) {
                moveTo(gameIndex + dir);
                return;
            }
        }
        var p = (page + dir + pageCount) % pageCount;
        var target = p * perPage + row * cols + (dir > 0 ? 0 : cols - 1);
        moveTo(Math.min(target, gameCount - 1));
    }

    function moveV(dir) {
        var slot = gameIndex % perPage;
        var target = page * perPage + (slot + (dir > 0 ? cols : perPage - cols)) % perPage;
        if (target < gameCount)
            moveTo(target);
        else
            sfxNav.play();
    }

    function switchCollection(dir) {
        var n = api.collections.count;
        collectionIndex = (collectionIndex + dir + n) % n;
        gameIndex = 0;
        save();
        sfxNav.play();
    }

    function launch() {
        var game = collection.games.get(gameIndex);
        if (!game)
            return;
        save();
        bgm.stop();
        sfxAccept.play();
        launchTimer.game = game;
        launchTimer.start();
    }

    Timer {
        id: launchTimer
        property var game: null
        interval: 400
        onTriggered: game.launch()
    }

    Keys.onPressed: {
        if (event.key === Qt.Key_Left) { moveH(-1); event.accepted = true; }
        else if (event.key === Qt.Key_Right) { moveH(1); event.accepted = true; }
        else if (event.key === Qt.Key_Up) { moveV(-1); event.accepted = true; }
        else if (event.key === Qt.Key_Down) { moveV(1); event.accepted = true; }
        else if (api.keys.isPrevPage(event) || api.keys.isPageUp(event)) { switchCollection(-1); event.accepted = true; }
        else if (api.keys.isNextPage(event) || api.keys.isPageDown(event)) { switchCollection(1); event.accepted = true; }
        else if (api.keys.isAccept(event)) { if (!event.isAutoRepeat) launch(); event.accepted = true; }
        else if (api.keys.isCancel(event)) { sfxBack.play(); event.accepted = true; }
    }

    Image {
        anchors.fill: parent
        source: "assets/local_sonic_bg.png"
        fillMode: Image.Stretch
    }

    Item {
        id: header
        x: 500
        y: 14
        width: 780
        height: 48
        clip: true

        Rectangle {
            anchors.centerIn: parent
            width: 340
            height: 48
            radius: 24
            color: "#cc0b2a8c"
            border.color: "#ffcc00"
            border.width: 3
        }

        PathView {
            id: collectionStrip
            anchors.fill: parent
            model: api.collections
            currentIndex: root.collectionIndex
            interactive: false
            pathItemCount: 3
            preferredHighlightBegin: 0.5
            preferredHighlightEnd: 0.5
            highlightRangeMode: PathView.StrictlyEnforceRange
            highlightMoveDuration: 220
            path: Path {
                startX: 0; startY: 24
                PathAttribute { name: "fade"; value: 0.45 }
                PathLine { x: 390; y: 24 }
                PathAttribute { name: "fade"; value: 1.0 }
                PathLine { x: 780; y: 24 }
                PathAttribute { name: "fade"; value: 0.45 }
            }
            delegate: Text {
                property bool current: PathView.isCurrentItem
                width: 340
                height: 48
                horizontalAlignment: Text.AlignHCenter
                verticalAlignment: Text.AlignVCenter
                text: modelData.name.toUpperCase()
                opacity: PathView.fade
                color: current ? "#ffcc00" : "#ffffff"
                font.pixelSize: current ? 26 : 18
                font.bold: true
                font.italic: true
                style: Text.Outline
                styleColor: "#0b2a8c"
            }
        }
    }

    Grid {
        id: grid
        x: 380
        y: 78
        columns: cols
        Repeater {
            model: perPage
            Item {
                property int idx: page * perPage + index
                property var game: idx < gameCount ? collection.games.get(idx) : null
                property bool selected: idx === gameIndex
                width: 296
                height: 254
                visible: game !== null

                Image {
                    anchors.centerIn: parent
                    width: 248
                    height: 248
                    source: "assets/local_icon_select_border.png"
                    visible: selected
                }
                Item {
                    anchors.centerIn: parent
                    width: parent.width * 0.88
                    height: parent.height * 0.6
                    scale: selected ? 1.12 : 1.0
                    Behavior on scale { NumberAnimation { duration: 120 } }

                    Image {
                        id: logo
                        anchors.fill: parent
                        source: game ? game.assets.logo : ""
                        sourceSize.width: 512
                        fillMode: Image.PreserveAspectFit
                        asynchronous: true
                    }
                    Text {
                        anchors.fill: parent
                        visible: logo.source == "" || logo.status === Image.Error
                        text: game ? game.title : ""
                        color: "#0b2a8c"
                        style: Text.Outline
                        styleColor: "#ffcc00"
                        font.pixelSize: 40
                        font.bold: true
                        font.italic: true
                        wrapMode: Text.WordWrap
                        horizontalAlignment: Text.AlignHCenter
                        verticalAlignment: Text.AlignVCenter
                        fontSizeMode: Text.Fit
                        minimumPixelSize: 18
                    }
                }
            }
        }
    }

    Row {
        anchors.horizontalCenter: grid.horizontalCenter
        y: 852
        spacing: 6
        Repeater {
            model: pageCount
            Image {
                width: 24
                height: 24
                source: index === page ? "assets/page_dot_on.png" : "assets/page_dot_off.png"
            }
        }
    }

    Audio { id: bgm; source: "assets/menu_bg_music.mp3"; volume: 0.6 }
    Item { id: sfxNav; function play() { p1.seek(0); p1.play(); } Audio { id: p1; source: "assets/navigation.wav" } }
    Item { id: sfxAccept; function play() { p2.seek(0); p2.play(); } Audio { id: p2; source: "assets/accept.wav" } }
    Item { id: sfxBack; function play() { p3.seek(0); p3.play(); } Audio { id: p3; source: "assets/back.wav" } }

    Connections {
        target: Qt.application
        function onStateChanged() {
            if (Qt.application.state !== Qt.ApplicationActive)
                bgm.stop();
        }
    }

    Component.onCompleted: {
        restore();
        bgm.play();
    }
}
