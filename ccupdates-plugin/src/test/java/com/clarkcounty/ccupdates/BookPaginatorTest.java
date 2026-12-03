package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.book.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BookPaginatorTest {
    private final BookPaginator pag = new BookPaginator("§6", "§5", "§8");

    private BookPaginator.Item item(String group, String title, int bodyLines) {
        List<String> body = new ArrayList<>();
        for (int i = 0; i < bodyLines; i++) body.add("Line number " + i + " with enough words to wrap across the page width a few times over.");
        return new BookPaginator.Item("§6" + title, group, List.of("§6§l" + title, "§5Oct 1, 2026", "§6§lReleased", ""), body);
    }

    @Test void wrapNeverExceedsLineWidthAndKeepsColours() {
        String text = "§5§lWonderfully long heading words that must wrap onto several lines without overflowing";
        List<String> lines = BookPaginator.wrap(text, TextMetrics.LINE_PX);
        assertTrue(lines.size() > 2);
        for (String l : lines) assertTrue(TextMetrics.width(l) <= TextMetrics.LINE_PX, l);
        assertTrue(lines.get(lines.size() - 1).startsWith("§5§l"), "colour/bold carried to wrapped lines");
    }

    @Test void veryLongWordIsHardSplit() {
        for (String l : BookPaginator.wrap("A" + "W".repeat(60), TextMetrics.LINE_PX)) assertTrue(TextMetrics.width(l) <= TextMetrics.LINE_PX);
    }

    @Test void everyPageHasAtMost14LinesAndEntryPagesEndWithContentsLink() {
        List<BookPaginator.Item> items = new ArrayList<>();
        for (int i = 0; i < 6; i++) items.add(item("Released", "Update " + i, i * 4));
        List<List<Line>> book = pag.paginate("Title", items, "Contents", 100);
        for (List<Line> page : book) assertTrue(page.size() <= BookPaginator.LINES_PER_PAGE, "page too long: " + page.size());
        for (int p = 1; p < book.size(); p++) {
            Line last = book.get(p).get(book.get(p).size() - 1);
            assertEquals(1, last.changePage(), "page " + (p + 1) + " must link back to contents");
        }
    }

    @Test void contentsLinksJumpToTheMatchingEntryInGivenOrder() {
        List<BookPaginator.Item> items = List.of(item("Released", "Newest", 2), item("Released", "Middle", 30), item("Released", "Oldest", 1));
        List<List<Line>> book = pag.paginate("Title", items, "Contents", 100);
        List<Line> links = book.get(0).stream().filter(l -> l.changePage() > 0).toList();
        assertEquals(3, links.size());
        for (int i = 0; i < 3; i++) {
            String title = i == 0 ? "Newest" : i == 1 ? "Middle" : "Oldest";
            assertTrue(book.get(links.get(i).changePage() - 1).get(0).text().contains(title), "link " + i + " lands on " + title);
        }
        assertTrue(links.get(0).changePage() < links.get(1).changePage() && links.get(1).changePage() < links.get(2).changePage());
    }

    @Test void longEntrySpillsToContinuationPages() {
        List<List<Line>> book = pag.paginate("T", List.of(item("Released", "Long", 25)), "Contents", 100);
        assertTrue(book.size() >= 3);
        assertTrue(book.get(2).get(0).text().contains("continued"));
    }

    @Test void manyEntriesPaginateTheContents() {
        List<BookPaginator.Item> items = new ArrayList<>();
        for (int i = 0; i < 30; i++) items.add(item(i < 15 ? "Released" : "In Development", "U" + i, 1));
        List<List<Line>> book = pag.paginate("T", items, "Contents", 100);
        long contentsPages = book.stream().takeWhile(pg -> pg.get(pg.size() - 1).changePage() != 1 || pg.stream().anyMatch(l -> l.changePage() > 1)).count();
        assertTrue(contentsPages >= 3);
        assertTrue(book.size() <= 100);
        // every link target exists
        for (List<Line> pg : book) for (Line l : pg) if (l.changePage() > 0) assertTrue(l.changePage() <= book.size());
    }

    @Test void pageBudgetDropsOldestEntriesOnly() {
        List<BookPaginator.Item> items = new ArrayList<>();
        for (int i = 0; i < 40; i++) items.add(item("Released", "U" + i, 14));
        List<List<Line>> book = pag.paginate("T", items, "Contents", 20);
        assertTrue(book.size() <= 20);
        long links = book.get(0).stream().filter(l -> l.changePage() > 0).count();
        assertTrue(links > 0 && links < 40);
        assertTrue(book.get(book.get(0).stream().filter(l -> l.changePage() > 0).findFirst().orElseThrow().changePage() - 1).get(0).text().contains("U0"));
    }
}
