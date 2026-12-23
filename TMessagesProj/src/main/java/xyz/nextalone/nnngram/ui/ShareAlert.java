/*
 * Copyright (C) 2019-2026 qwq233 <qwq233@qwq2333.top>
 * https://github.com/qwq233/Nullgram
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this software.
 *  If not, see
 * <https://www.gnu.org/licenses/>
 */

package xyz.nextalone.nnngram.ui;

import android.content.Context;
import android.text.TextUtils;

import androidx.collection.LongSparseArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;

import java.util.ArrayList;

public class ShareAlert extends org.telegram.ui.Components.ShareAlert {

    private static final long DIALOG_ID_TODO = 5687925428L;
    private static final long DIALOG_ID_MEMOS_BOT = 1154946997L;
    private static final long[] FAVORITE_DIALOG_IDS = new long[] {
            DIALOG_ID_MEMOS_BOT,
            DIALOG_ID_TODO
    };

    private final Runnable openKeyboardRunnable = this::openCommentKeyboard;

    public static ShareAlert createShareAlert(final Context context, MessageObject messageObject, final String text, boolean channel, final String copyLink, boolean fullScreen) {
        ArrayList<MessageObject> arrayList = null;
        if (messageObject != null) {
            arrayList = new ArrayList<>(1);
            arrayList.add(messageObject);
        }
        return new ShareAlert(context, null, arrayList, text, channel, copyLink, fullScreen, null);
    }

    public ShareAlert(final Context context, ChatActivity fragment, ArrayList<MessageObject> messages, final String text, boolean channel, final String copyLink, boolean fullScreen, Theme.ResourcesProvider resourcesProvider) {
        super(context, fragment, messages, text, null, channel, copyLink, null, fullScreen, false, false, false, null, resourcesProvider);
        waitingKeyboard = true;
        selectInitialDialog(DIALOG_ID_MEMOS_BOT);
    }

    @Override
    public void show() {
        super.show();
        AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
        AndroidUtilities.runOnUIThread(openKeyboardRunnable, 50);
    }

    @Override
    public void dismiss() {
        AndroidUtilities.cancelRunOnUIThread(openKeyboardRunnable);
        super.dismiss();
    }

    @Override
    protected boolean fetchCustomDialogs(ArrayList<TLRPC.Dialog> dialogs, LongSparseArray<TLRPC.Dialog> dialogsMap) {
        MessagesController messagesController = MessagesController.getInstance(currentAccount);
        for (long dialogId : FAVORITE_DIALOG_IDS) {
            TLRPC.Dialog dialog = messagesController.dialogs_dict.get(dialogId);
            if (dialog == null) {
                dialog = new TLRPC.TL_dialog();
                dialog.id = dialogId;
            }
            dialogs.add(dialog);
            dialogsMap.put(dialogId, dialog);
        }
        return true;
    }

    @Override
    protected boolean onCustomSend(String comment, String textToSend, boolean withSound, int scheduleDate) {
        if (selectedDialogs.size() == 0) {
            return true;
        }
        String content = resolveContent(textToSend);
        if (TextUtils.isEmpty(content) && sendingMessageObjects != null && !sendingMessageObjects.isEmpty()) {
            return false;
        }

        String trimmedComment = comment != null ? comment.trim() : "";
        SendMessagesHelper sendMessagesHelper = SendMessagesHelper.getInstance(currentAccount);
        MessagesController messagesController = MessagesController.getInstance(currentAccount);
        int sentCount = 0;

        for (int a = 0; a < selectedDialogs.size(); a++) {
            long dialogId = selectedDialogs.keyAt(a);
            TLRPC.Dialog dialog = selectedDialogs.valueAt(a);
            String formatted = formatFavoriteMessage(dialogId, trimmedComment, content);
            if (TextUtils.isEmpty(formatted)) {
                continue;
            }
            boolean isMonoForum = messagesController.isMonoForum(dialogId);
            TLRPC.TL_forumTopic topic = dialog != null ? selectedDialogTopics.get(dialog) : null;
            long monoForumPeerId = topic != null && isMonoForum ? DialogObject.getPeerDialogId(topic.from_id) : 0;
            MessageObject replyTopMsg = topic != null && !isMonoForum && topic.topicStartMessage != null
                    ? new MessageObject(currentAccount, topic.topicStartMessage, false, false)
                    : null;
            if (replyTopMsg != null) {
                replyTopMsg.isTopicMainMessage = true;
            }
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                    formatted,
                    dialogId,
                    replyTopMsg,
                    replyTopMsg,
                    null,
                    true,
                    null,
                    null,
                    null,
                    withSound,
                    scheduleDate,
                    0,
                    null,
                    false
            );
            params.monoForumPeer = monoForumPeerId;
            sendMessagesHelper.sendMessage(params);
            sentCount++;
        }

        if (sentCount > 0) {
            int count = sendingMessageObjects != null && !sendingMessageObjects.isEmpty() ? sendingMessageObjects.size() : 1;
            TLRPC.TL_forumTopic singleTopic = selectedDialogs.size() == 1 ? selectedDialogTopics.get(selectedDialogs.valueAt(0)) : null;
            onSend(selectedDialogs, count, singleTopic, true);
        }
        return true;
    }

    private String resolveContent(String textToSend) {
        if (sendingMessageObjects != null && !sendingMessageObjects.isEmpty()) {
            for (int i = 0, n = sendingMessageObjects.size(); i < n; i++) {
                MessageObject msg = sendingMessageObjects.get(i);
                if (msg != null && !TextUtils.isEmpty(msg.caption)) {
                    return msg.caption.toString();
                }
            }
            for (int i = 0, n = sendingMessageObjects.size(); i < n; i++) {
                MessageObject msg = sendingMessageObjects.get(i);
                if (msg != null && msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.message)) {
                    return msg.messageOwner.message;
                }
            }
            return "";
        }
        return textToSend != null ? textToSend : "";
    }

    private static String formatFavoriteMessage(long dialogId, String trimmedComment, String content) {
        if (dialogId == DIALOG_ID_TODO) {
            String prefix = TextUtils.isEmpty(trimmedComment) ? "- [ ] #todo" : "- [ ] " + trimmedComment;
            return TextUtils.isEmpty(content) ? prefix : prefix + " " + content;
        }
        if (TextUtils.isEmpty(trimmedComment)) {
            return content;
        }
        return TextUtils.isEmpty(content) ? trimmedComment : trimmedComment + "\n" + content;
    }
}
