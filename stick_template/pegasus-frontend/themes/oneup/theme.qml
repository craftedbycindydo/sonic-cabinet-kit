import QtQuick 2.4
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
    property var currentGame: gameCount ? collection.games.get(gameIndex) : null
    property real s: Math.max(0.1, Math.min(width / 1280, height / 1024))
    property real artW: Math.max(width, height * 4 / 3)
    property real contentX: Math.min(artW * 0.31, width * 0.36)
    property real contentW: width - contentX - 24 * s
    property real footerH: height * 0.13
    property real dash: 0
    property real dashMax: 260 * s
    property real rush: Math.min(1, Math.abs(dash) / dashMax)

    function kick(k) {
        dash = k * dashMax;
        dashAnim.restart();
    }

    NumberAnimation {
        id: dashAnim
        target: root
        property: "dash"
        to: 0
        duration: 200
        easing.type: Easing.OutCubic
    }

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
        var before = page;
        moveTo(Math.min(target, gameCount - 1));
        if (page !== before)
            kick(dir * 0.5);
    }

    function moveV(dir) {
        var slot = gameIndex % perPage;
        var step = dir > 0 ? cols : perPage - cols;
        for (var i = 0; i < perPage / cols; i++) {
            slot = (slot + step) % perPage;
            var target = page * perPage + slot;
            if (target < gameCount && target !== gameIndex) {
                moveTo(target);
                return;
            }
        }
        sfxNav.play();
    }

    function switchCollection(dir) {
        var n = api.collections.count;
        collectionIndex = (collectionIndex + dir + n) % n;
        gameIndex = 0;
        save();
        sfxNav.play();
        kick(dir);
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
        fillMode: Image.PreserveAspectCrop
        horizontalAlignment: Image.AlignLeft
        verticalAlignment: Image.AlignTop
    }

    Item {
        id: header
        x: root.contentX
        y: 14 * root.s
        width: root.contentW
        height: 48 * root.s
        clip: true

        function nameAt(d) {
            var n = api.collections.count;
            return n ? api.collections.get((root.collectionIndex + d + n) % n).name.toUpperCase() : "";
        }

        TextMetrics {
            id: currentSize
            text: current.text
            font.pixelSize: 26 * root.s
            font.bold: true
            font.italic: true
        }

        Rectangle {
            id: pill
            anchors.centerIn: parent
            width: Math.min(parent.width - 40 * root.s, currentSize.advanceWidth + 64 * root.s)
            height: parent.height
            radius: height / 2
            color: "#0b4ea0"
            border.color: "#ffcc00"
            border.width: 3 * root.s
            Behavior on width { NumberAnimation { duration: 150 } }
        }

        Text {
            id: current
            anchors.centerIn: pill
            width: pill.width - 40 * root.s
            height: pill.height
            horizontalAlignment: Text.AlignHCenter
            verticalAlignment: Text.AlignVCenter
            text: header.nameAt(0)
            color: "#ffcc00"
            font.pixelSize: 26 * root.s
            font.bold: true
            font.italic: true
            fontSizeMode: Text.HorizontalFit
            minimumPixelSize: 14 * root.s
        }

        Text {
            anchors.right: pill.left
            anchors.rightMargin: 20 * root.s
            anchors.verticalCenter: pill.verticalCenter
            width: Math.max(0, pill.x - 20 * root.s)
            visible: api.collections.count > 2
            horizontalAlignment: Text.AlignRight
            text: header.nameAt(-1)
            opacity: 0.8
            color: "#ffffff"
            font.pixelSize: 18 * root.s
            font.bold: true
            font.italic: true
            fontSizeMode: Text.HorizontalFit
            minimumPixelSize: 13 * root.s
            elide: Text.ElideLeft
            style: Text.Outline
            styleColor: "#0b4ea0"
        }

        Text {
            anchors.left: pill.right
            anchors.leftMargin: 20 * root.s
            anchors.verticalCenter: pill.verticalCenter
            width: Math.max(0, header.width - pill.x - pill.width - 20 * root.s)
            visible: api.collections.count > 1
            text: header.nameAt(1)
            opacity: 0.8
            color: "#ffffff"
            font.pixelSize: 18 * root.s
            font.bold: true
            font.italic: true
            fontSizeMode: Text.HorizontalFit
            minimumPixelSize: 13 * root.s
            elide: Text.ElideRight
            style: Text.Outline
            styleColor: "#0b4ea0"
        }
    }

    Item {
        id: stage
        x: root.contentX
        y: 72 * root.s
        width: root.width - root.contentX
        height: root.height - root.footerH - 156 * root.s
        clip: true

        Repeater {
            model: 5
            Rectangle {
                visible: root.rush > 0
                opacity: root.rush * 0.85
                color: "#ffffff"
                width: root.contentW * (0.2 + (index * 3) % 5 * 0.07)
                height: (3 + index % 2 * 2) * root.s
                radius: height / 2
                x: root.contentW * ((index * 4) % 7) / 9 + root.dash * (1.2 + index * 0.3)
                y: stage.height * (0.1 + index * 0.2)
            }
        }

        Grid {
            id: grid
            width: root.contentW
            columns: cols
            opacity: 1 - root.rush * 0.7
            transform: Translate { x: root.dash }

            Repeater {
                model: perPage
                Item {
                    id: cell
                    property int idx: page * perPage + index
                    property var game: idx < gameCount ? collection.games.get(idx) : null
                    property bool selected: idx === gameIndex
                    width: grid.width / cols
                    height: stage.height * cols / perPage
                    visible: game !== null
                    onSelectedChanged: if (selected) flipAnim.restart()

                    NumberAnimation {
                        id: flipAnim
                        target: flip
                        property: "angle"
                        from: 180
                        to: 360
                        duration: 240
                        easing.type: Easing.OutCubic
                    }

                    Item {
                        id: ring
                        anchors.centerIn: parent
                        width: Math.min(cell.width, cell.height) * 0.98
                        height: width
                        opacity: cell.selected ? 1 : 0
                        scale: cell.selected ? 1 : 0.7
                        visible: opacity > 0
                        Behavior on opacity { NumberAnimation { duration: 120 } }
                        Behavior on scale { NumberAnimation { duration: 200; easing.type: Easing.OutBack } }
                        transform: Rotation {
                            id: flip
                            origin.x: ring.width / 2
                            origin.y: ring.height / 2
                            axis { x: 0; y: 1; z: 0 }
                        }

                        Image {
                            anchors.fill: parent
                            source: "assets/local_icon_select_border.png"
                        }
                        Item {
                            id: orbit
                            anchors.fill: parent
                            RotationAnimation on rotation {
                                from: 0
                                to: 360
                                duration: 2400
                                loops: Animation.Infinite
                                running: cell.selected
                            }
                            Rectangle {
                                x: (orbit.width - width) / 2
                                y: orbit.height * 0.117 - height / 2
                                width: 30 * root.s
                                height: 4 * root.s
                                radius: height / 2
                                color: "#ffffff"
                            }
                            Rectangle {
                                x: (orbit.width - width) / 2
                                y: orbit.height * 0.117 - height / 2
                                width: 4 * root.s
                                height: 30 * root.s
                                radius: width / 2
                                color: "#ffffff"
                            }
                        }
                    }

                    Item {
                        anchors.centerIn: parent
                        width: parent.width * 0.86
                        height: parent.height * 0.6
                        scale: cell.selected ? 1.12 : 1.0
                        Behavior on scale { NumberAnimation { duration: 220; easing.type: Easing.OutBack; easing.overshoot: 2.5 } }

                        Image {
                            id: logo
                            anchors.fill: parent
                            source: cell.game ? cell.game.assets.logo : ""
                            sourceSize.width: 512
                            fillMode: Image.PreserveAspectFit
                            asynchronous: true
                        }
                        Text {
                            anchors.fill: parent
                            visible: logo.source == "" || logo.status === Image.Error
                            text: cell.game ? cell.game.title : ""
                            color: "#0b4ea0"
                            style: Text.Outline
                            styleColor: "#ffcc00"
                            font.pixelSize: 40 * root.s
                            font.bold: true
                            font.italic: true
                            wrapMode: Text.WordWrap
                            horizontalAlignment: Text.AlignHCenter
                            verticalAlignment: Text.AlignVCenter
                            fontSizeMode: Text.Fit
                            minimumPixelSize: 18 * root.s
                        }
                    }
                }
            }
        }
    }

    Row {
        x: root.contentX + (root.contentW - width) / 2
        y: stage.y + stage.height + 4 * root.s
        spacing: 6 * root.s
        visible: pageCount > 1 && pageCount * 26 * root.s <= root.contentW
        Repeater {
            model: pageCount
            Image {
                width: 20 * root.s
                height: width
                source: index === page ? "assets/page_dot_on.png" : "assets/page_dot_off.png"
            }
        }
    }

    Text {
        id: meta
        anchors.right: parent.right
        anchors.rightMargin: 36 * root.s
        anchors.verticalCenter: title.verticalCenter
        text: (root.collection ? root.collection.name.toUpperCase() + "  ·  " : "") + (gameCount ? (gameIndex + 1) + " / " + gameCount : "NO GAMES")
        color: "#ffffff"
        font.pixelSize: 18 * root.s
        font.bold: true
        font.italic: true
        style: Text.Outline
        styleColor: "#0b4ea0"
    }

    Text {
        id: title
        x: root.contentX + 12 * root.s
        y: stage.y + stage.height + 30 * root.s
        width: meta.x - x - 24 * root.s
        height: 44 * root.s
        verticalAlignment: Text.AlignVCenter
        text: root.currentGame ? root.currentGame.title.toUpperCase() : ""
        color: "#ffcc00"
        font.pixelSize: 28 * root.s
        font.bold: true
        font.italic: true
        elide: Text.ElideRight
        style: Text.Outline
        styleColor: "#0b4ea0"
    }

    Rectangle {
        id: footer
        anchors.bottom: parent.bottom
        width: parent.width
        height: root.footerH
        color: "#fbb023"

        Rectangle {
            width: parent.width
            height: 6 * root.s
            color: "#0b4ea0"
        }

        Column {
            anchors.centerIn: parent
            anchors.verticalCenterOffset: 3 * root.s
            spacing: 10 * root.s

            Row {
                anchors.horizontalCenter: parent.horizontalCenter
                spacing: 44 * root.s
                Repeater {
                    model: [
                        { b: ["#e2231a"], t: "PLAY" },
                        { b: ["#f47b20"], t: "BACK" },
                        { b: ["#007dc5", "#ffffff"], t: "CHANGE SYSTEM" }
                    ]
                    Row {
                        property string label: modelData.t
                        spacing: 10 * root.s
                        Repeater {
                            model: modelData.b
                            Rectangle {
                                width: 36 * root.s
                                height: width
                                radius: width / 2
                                color: modelData
                                border.color: "#ffffff"
                                border.width: 3 * root.s
                                Text {
                                    anchors.centerIn: parent
                                    visible: modelData === "#ffffff"
                                    text: "1P"
                                    color: "#0b4ea0"
                                    font.pixelSize: 16 * root.s
                                    font.bold: true
                                }
                            }
                        }
                        Text {
                            anchors.verticalCenter: parent.verticalCenter
                            text: label
                            color: "#0b4ea0"
                            font.pixelSize: 24 * root.s
                            font.bold: true
                            font.italic: true
                        }
                    }
                }
            }

            Text {
                anchors.horizontalCenter: parent.horizontalCenter
                text: "HOLD 1P IN GAME = MENU (RESUME / RESTART)"
                color: "#0b4ea0"
                font.pixelSize: 18 * root.s
                font.bold: true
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
