package dev.cleargrade.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import dev.cleargrade.application.model.BatchImportResult;
import dev.cleargrade.application.model.UpsertCounts;
import dev.cleargrade.application.port.out.ImportBatchOutputPort;
import dev.cleargrade.application.port.out.ImportRowErrorOutputPort;
import dev.cleargrade.application.port.out.StudentOutputPort;
import dev.cleargrade.domain.DomainValidationException;
import dev.cleargrade.domain.batch.ImportCounts;
import dev.cleargrade.domain.batch.RowError;
import dev.cleargrade.domain.student.Student;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** T3: one atomic transaction for upserts, error occurrences, final counts and COMPLETED. */
@Component
public class BatchFinalisationTx {

	private final StudentOutputPort students;
	private final ImportRowErrorOutputPort rowErrors;
	private final ImportBatchOutputPort batches;
	private final Clock clock;

	public BatchFinalisationTx(StudentOutputPort students, ImportRowErrorOutputPort rowErrors,
			ImportBatchOutputPort batches, Clock clock) {
		this.students = students;
		this.rowErrors = rowErrors;
		this.batches = batches;
		this.clock = clock;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public BatchImportResult process(long batchId, List<Student> acceptedStudents, List<RowError> errors,
			int rejectedRows) {
		UpsertCounts upserts = this.students.upsertAll(acceptedStudents, batchId, this.clock.instant());
		int errorCount = this.rowErrors.saveAll(errors, batchId);
		long importedCount = (long) upserts.newCount() + upserts.changedCount() + upserts.unchangedCount();
		long rowsRead = importedCount + rejectedRows;
		if (importedCount > Integer.MAX_VALUE || rowsRead > Integer.MAX_VALUE) {
			throw new DomainValidationException("Import count aggregate exceeds the supported integer range");
		}
		ImportCounts counts = new ImportCounts(
				(int) rowsRead,
				upserts.newCount(),
				upserts.changedCount(),
				upserts.unchangedCount(),
				rejectedRows,
				errorCount);
		Instant finishedAt = this.clock.instant();
		this.batches.complete(batchId, counts, finishedAt);
		return new BatchImportResult(batchId, counts);
	}
}
