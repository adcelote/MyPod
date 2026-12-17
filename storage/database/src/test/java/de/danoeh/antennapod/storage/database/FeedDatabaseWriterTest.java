package de.danoeh.antennapod.storage.database;

import android.content.Context;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterfaceStub;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class FeedDatabaseWriterTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        DownloadServiceInterface.setImpl(new DownloadServiceInterfaceStub());
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.close();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
    }

    @Test
    public void testStoreNewFeedKeepsOnlyNewestItem() {
        Feed feed = createFeed();
        for (int i = 0; i < 3; i++) {
            feed.getItems().add(createItem("item-" + i, "Item " + i, new Date(i), feed));
        }
        Feed updatedFeed = FeedDatabaseWriter.updateFeed(context, feed, false);
        List<FeedItem> storedItems = DBReader.getFeedItemList(updatedFeed, FeedItemFilter.unfiltered(),
                SortOrder.EPISODE_TITLE_A_Z, 0, Integer.MAX_VALUE);
        assertEquals(1, storedItems.size());
        assertEquals("item-2", storedItems.get(0).getItemIdentifier());
    }

    @Test
    public void testNewerItemReplacesOlderItem() {
        Feed feed = createFeed();
        for (int i = 0; i < 3; i++) {
            feed.getItems().add(createItem("item-" + i, "Item " + i, new Date(i), feed));
        }
        feed = FeedDatabaseWriter.updateFeed(context, feed, false);

        Feed updatedFeed = createFeed();
        updatedFeed.setId(feed.getId());
        for (int i = 3; i < 6; i++) {
            updatedFeed.getItems().add(createItem("item-" + i, "Item " + i, new Date(i), feed));
        }
        FeedDatabaseWriter.updateFeed(context, updatedFeed, false);

        List<FeedItem> dbItems = DBReader.getFeedItemList(feed, FeedItemFilter.unfiltered(),
                SortOrder.EPISODE_TITLE_A_Z, 0, Integer.MAX_VALUE);
        assertEquals(1, dbItems.size());
        assertEquals("item-5", dbItems.get(0).getItemIdentifier());
    }

    @Test
    public void testStartedItemIsKeptWhenNewerItemArrives() {
        Feed feed = createFeed();
        FeedItem started = createItem("item-0", "Item 0", new Date(0), feed);
        started.getMedia().setPosition(1000);
        feed.getItems().add(started);
        feed = FeedDatabaseWriter.updateFeed(context, feed, false);

        Feed updatedFeed = createFeed();
        updatedFeed.setId(feed.getId());
        for (int i = 1; i < 3; i++) {
            updatedFeed.getItems().add(createItem("item-" + i, "Item " + i, new Date(i), feed));
        }
        FeedDatabaseWriter.updateFeed(context, updatedFeed, false);

        List<FeedItem> dbItems = DBReader.getFeedItemList(feed, FeedItemFilter.unfiltered(),
                SortOrder.EPISODE_TITLE_A_Z, 0, Integer.MAX_VALUE);
        assertEquals(2, dbItems.size());
        assertEquals("item-0", dbItems.get(0).getItemIdentifier());
        assertEquals("item-2", dbItems.get(1).getItemIdentifier());
    }

    @Test
    public void testLocalFeedKeepsAllItems() {
        Feed feed = new Feed(Feed.PREFIX_LOCAL_FOLDER + "album", null, "Album");
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < 3; i++) {
            feed.getItems().add(createItem("track-" + i, "Track " + i, new Date(i), feed));
        }
        Feed updatedFeed = FeedDatabaseWriter.updateFeed(context, feed, false);
        List<FeedItem> storedItems = DBReader.getFeedItemList(updatedFeed, FeedItemFilter.unfiltered(),
                SortOrder.EPISODE_TITLE_A_Z, 0, Integer.MAX_VALUE);
        assertEquals(3, storedItems.size());
    }

    @Test
    public void testDuplicateItemsInFeedCollapseToOne() {
        Feed feed = createFeed();
        feed.getItems().add(createItem("id1", "Duplicate Title", feed));
        feed.getItems().add(createItem("id2", "Duplicate Title", feed));
        Feed stored = FeedDatabaseWriter.updateFeed(context, feed, false);

        List<FeedItem> dbItems = DBReader.getFeedItemList(stored, FeedItemFilter.unfiltered(),
                SortOrder.EPISODE_TITLE_A_Z, 0, Integer.MAX_VALUE);
        assertEquals(1, dbItems.size());
        assertTrue(DBReader.getDownloadLog().isEmpty());
    }

    @Test
    public void testGuidUpdated() {
        Feed feed = createFeed();
        feed.getItems().add(createItem("old-id", "Unique Title", feed));
        FeedDatabaseWriter.updateFeed(context, feed, false);

        Feed newFeed = createFeed();
        newFeed.getItems().add(createItem("new-id", "Unique Title", newFeed));
        Feed stored = FeedDatabaseWriter.updateFeed(context, newFeed, false);

        assertEquals(1, stored.getItems().size());
        assertEquals("new-id", stored.getItems().get(0).getItemIdentifier());
    }

    @Test
    public void testUpdateFeedNewFeed() {
        final int numItems = 10;

        Feed feed = createFeed();
        for (int i = 0; i < numItems; i++) {
            feed.getItems().add(new FeedItem(0, "item " + i, "id " + i, "link " + i,
                    new Date(), FeedItem.UNPLAYED, feed));
        }
        Feed newFeed = FeedDatabaseWriter.updateFeed(context, feed, false);

        assertEquals(feed.getId(), newFeed.getId());
        assertTrue(feed.getId() != 0);
        for (FeedItem item : feed.getItems()) {
            assertFalse(item.isPlayed());
            assertTrue(item.getId() != 0);
        }
    }

    /** Two feeds with the same title, but different download URLs should be treated as different feeds. */
    @Test
    public void testUpdateFeedSameTitle() {
        Feed feed1 = createFeed();
        Feed feed2 = createFeed();
        feed2.setDownloadUrl("different url");

        Feed savedFeed1 = FeedDatabaseWriter.updateFeed(context, feed1, false);
        Feed savedFeed2 = FeedDatabaseWriter.updateFeed(context, feed2, false);

        assertTrue(savedFeed1.getId() != savedFeed2.getId());
    }

    @Test
    public void testUpdateFeedUpdatedFeed() {
        final int numItemsOld = 10;
        final int numItemsNew = 10;

        final Feed feed = createFeed();
        for (int i = 0; i < numItemsOld; i++) {
            feed.getItems().add(new FeedItem(0, "item " + i, "id " + i, "link " + i,
                    new Date(i), FeedItem.PLAYED, feed));
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();

        assertTrue(feed.getId() != 0);
        final long feedID = feed.getId();
        feed.setId(0);
        for (FeedItem item : feed.getItems()) {
            item.setId(0);
        }

        for (int i = numItemsOld; i < numItemsNew + numItemsOld; i++) {
            feed.getItems().add(0, new FeedItem(0, "item " + i, "id " + i, "link " + i,
                    new Date(i), FeedItem.UNPLAYED, feed));
        }

        final Feed newFeed = FeedDatabaseWriter.updateFeed(context, feed, false);
        assertNotSame(newFeed, feed);
        assertEquals(feedID, newFeed.getId());

        final Feed feedFromDB = DBReader.getFeed(newFeed.getId(), false, 0, Integer.MAX_VALUE);
        assertNotNull(feedFromDB);
        assertEquals(1, feedFromDB.getItems().size());
        assertEquals("id 19", feedFromDB.getItems().get(0).getItemIdentifier());
        assertFalse(feedFromDB.getItems().get(0).isPlayed());
    }

    @Test
    public void testUpdateFeedMediaUrlResetState() {
        final Feed feed = createFeed();
        FeedItem item = new FeedItem(0, "item", "id", "link", new Date(), FeedItem.PLAYED, feed);
        feed.setItems(Collections.singletonList(item));

        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();

        // ensure that objects have been saved in db, then reset
        assertTrue(feed.getId() != 0);
        assertTrue(item.getId() != 0);

        FeedMedia media = new FeedMedia(item, "url", 1024, "mime/type");
        item.setMedia(media);
        List<FeedItem> list = new ArrayList<>();
        list.add(item);
        feed.setItems(list);

        final Feed newFeed = FeedDatabaseWriter.updateFeed(context, feed, false);
        assertNotSame(newFeed, feed);

        final Feed feedFromDB = DBReader.getFeed(newFeed.getId(), false, 0, Integer.MAX_VALUE);
        final FeedItem feedItemFromDB = feedFromDB.getItems().get(0);
        assertTrue(feedItemFromDB.isNew());
    }

    @Test
    public void testUpdateFeedRemoveUnlistedItems() {
        final Feed feed = createFeed();
        for (int i = 0; i < 10; i++) {
            feed.getItems().add(
                    new FeedItem(0, "item " + i, "id " + i, "link " + i, new Date(i), FeedItem.PLAYED, feed));
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();

        // delete some items
        feed.getItems().subList(0, 2).clear();
        Feed newFeed = FeedDatabaseWriter.updateFeed(context, feed, true);
        assertEquals(1, newFeed.getItems().size());

        Feed feedFromDB = DBReader.getFeed(newFeed.getId(), false, 0, Integer.MAX_VALUE);
        assertEquals(1, feedFromDB.getItems().size());
        assertEquals("id 9", feedFromDB.getItems().get(0).getItemIdentifier());
    }

    @Test
    public void testUpdateFeedSetDuplicate() {
        final Feed feed = createFeed();
        for (int i = 0; i < 10; i++) {
            FeedItem item =
                    new FeedItem(0, "item " + i, "id " + i, "link " + i, new Date(i), FeedItem.PLAYED, feed);
            FeedMedia media = new FeedMedia(item, "download url " + i, 123, "media/mp3");
            item.setMedia(media);
            feed.getItems().add(item);
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();

        FeedItem item = feed.getItemAtIndex(9);
        item.setItemIdentifier("id 9-duplicate");
        item.setTitle("item 9 duplicate");
        Feed newFeed = FeedDatabaseWriter.updateFeed(context, feed, false);
        assertEquals(1, newFeed.getItems().size());

        Feed feedFromDB = DBReader.getFeed(newFeed.getId(), false, 0, Integer.MAX_VALUE);
        assertEquals(1, feedFromDB.getItems().size());

        FeedItem updatedItem = feedFromDB.getItemAtIndex(0);
        assertEquals("item 9 duplicate", updatedItem.getTitle());
        assertEquals("id 9-duplicate", updatedItem.getItemIdentifier());
    }


    private Feed createFeed() {
        Feed feed = new Feed("url", null, null);
        feed.setItems(new ArrayList<>());
        return feed;
    }

    private FeedItem createItem(String identifier, String title, Feed feed) {
        return createItem(identifier, title, null, feed);
    }

    private FeedItem createItem(String identifier, String title, Date pubDate, Feed feed) {
        FeedItem item = new FeedItem();
        item.setPubDate(pubDate);
        item.setItemIdentifier(identifier);
        item.setTitle(title);
        item.setMedia(new FeedMedia(item, "url-" + title, 2, "mime"));
        item.setFeed(feed);
        return item;
    }
}
