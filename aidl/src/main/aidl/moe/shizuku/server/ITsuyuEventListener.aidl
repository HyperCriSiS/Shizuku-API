package moe.shizuku.server;

/** Gets the events of a stream of ITsuyuService. A listener that does not take them in time is dropped. */
oneway interface ITsuyuEventListener {

    /**
     * @param stream an EVENT value of rikka.shizuku.TsuyuConstants
     * @param event  what happened, see the EVENT keys
     */
    void onEvent(int stream, in Bundle event) = 1;
}
