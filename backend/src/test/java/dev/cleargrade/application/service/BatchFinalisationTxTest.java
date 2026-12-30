package dev.cleargrade.application.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import dev.cleargrade.application.model.UpsertCounts;
import dev.cleargrade.application.port.out.ImportBatchOutputPort;
import dev.cleargrade.application.port.out.ImportRowErrorOutputPort;
import dev.cleargrade.application.port.out.StudentOutputPort;
import dev.cleargrade.domain.DomainValidationException;
import org.junit.jupiter.api.Test;

/** Count aggregates must be guarded before narrowing to the persisted INTEGER columns. */
class BatchFinalisationTxTest {

	@Test
	void overflowingImportedTotalIsRejectedBeforeCountsAreConstructed() {
		StudentOutputPort students = mock(StudentOutputPort.class);
		ImportRowErrorOutputPort rowErrors = mock(ImportRowErrorOutputPort.class);
		ImportBatchOutputPort batches = mock(ImportBatchOutputPort.class);
		when(students.upsertAll(anyList(), anyLong(), any(Instant.class)))
				.thenReturn(new UpsertCounts(Integer.MAX_VALUE, 1, 0));
		when(rowErrors.saveAll(anyList(), anyLong())).thenReturn(0);
		BatchFinalisationTx tx = new BatchFinalisationTx(students, rowErrors, batches,
				Clock.fixed(Instant.parse("2026-11-19T00:00:00Z"), ZoneOffset.UTC));

		assertThrows(DomainValidationException.class, () -> tx.process(1L, List.of(), List.of(), 0));
	}

	@Test
	void overflowingRowsReadTotalIsRejectedBeforeCountsAreConstructed() {
		StudentOutputPort students = mock(StudentOutputPort.class);
		ImportRowErrorOutputPort rowErrors = mock(ImportRowErrorOutputPort.class);
		ImportBatchOutputPort batches = mock(ImportBatchOutputPort.class);
		when(students.upsertAll(anyList(), anyLong(), any(Instant.class)))
				.thenReturn(new UpsertCounts(Integer.MAX_VALUE, 0, 0));
		when(rowErrors.saveAll(anyList(), anyLong())).thenReturn(0);
		BatchFinalisationTx tx = new BatchFinalisationTx(students, rowErrors, batches,
				Clock.fixed(Instant.parse("2026-11-19T00:00:00Z"), ZoneOffset.UTC));

		assertThrows(DomainValidationException.class,
				() -> tx.process(1L, List.of(), List.of(), Integer.MAX_VALUE));
	}

	@Test
	void finishedAtIsCapturedAfterUpsertsSoDurationIncludesFinalisation() {
		StudentOutputPort students = mock(StudentOutputPort.class);
		ImportRowErrorOutputPort rowErrors = mock(ImportRowErrorOutputPort.class);
		ImportBatchOutputPort batches = mock(ImportBatchOutputPort.class);
		Instant started = Instant.parse("2026-11-19T00:00:00Z");
		Instant afterUpsert = started.plus(Duration.ofSeconds(5));
		AtomicReference<Instant> now = new AtomicReference<>(started);
		Clock clock = new Clock() {
			@Override
			public ZoneOffset getZone() {
				return ZoneOffset.UTC;
			}

			@Override
			public Clock withZone(java.time.ZoneId zone) {
				return this;
			}

			@Override
			public Instant instant() {
				return now.get();
			}
		};
		when(students.upsertAll(anyList(), anyLong(), any(Instant.class))).thenAnswer(invocation -> {
			now.set(afterUpsert);
			return new UpsertCounts(1, 0, 0);
		});
		when(rowErrors.saveAll(anyList(), anyLong())).thenReturn(0);
		BatchFinalisationTx tx = new BatchFinalisationTx(students, rowErrors, batches, clock);

		tx.process(1L, List.of(), List.of(), 0);

		verify(batches).complete(eq(1L), any(), eq(afterUpsert));
	}
}
