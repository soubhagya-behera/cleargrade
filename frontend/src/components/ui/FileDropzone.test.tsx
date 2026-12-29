import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { FileDropzone } from './FileDropzone';

const csvFile = (name = 'marks.csv') => new File(['a,b\n1,2'], name, { type: 'text/csv' });

function renderDropzone(overrides: Partial<Parameters<typeof FileDropzone>[0]> = {}) {
  const onFile = vi.fn();
  const onRemove = vi.fn();
  render(<FileDropzone onFile={onFile} onRemove={onRemove} maxBytes={10 * 1024 * 1024} {...overrides} />);
  const input = screen.getByLabelText('Choose CSV file') as HTMLInputElement;
  return { onFile, onRemove, input };
}

describe('FileDropzone', () => {
  it('renders a full-cover native input instead of a visually hidden one', () => {
    const { input } = renderDropzone();

    expect(input.type).toBe('file');
    expect(input.classList.contains('cg-dropzone-input')).toBe(true);
    expect(input.classList.contains('sr-only')).toBe(false);
    expect(input.disabled).toBe(false);
  });

  it('opens the picker exactly once from the Choose file button', async () => {
    const user = userEvent.setup();
    const { input } = renderDropzone();
    const inputClicks = vi.fn();
    input.addEventListener('click', inputClicks);

    await user.click(screen.getByRole('button', { name: 'Choose file' }));

    expect(inputClicks).toHaveBeenCalledTimes(1);
  });

  it('opens the picker from a direct click on the file input', async () => {
    const user = userEvent.setup();
    const { input } = renderDropzone();
    const inputClicks = vi.fn();
    input.addEventListener('click', inputClicks);

    await user.click(input);

    expect(inputClicks).toHaveBeenCalledTimes(1);
  });

  it('Choose a different file opens the picker once and does not change the selection itself', async () => {
    const user = userEvent.setup();
    const { onFile, input } = renderDropzone({ file: csvFile() });
    const inputClicks = vi.fn();
    input.addEventListener('click', inputClicks);

    await user.click(screen.getByRole('button', { name: 'Choose a different file' }));

    expect(inputClicks).toHaveBeenCalledTimes(1);
    expect(onFile).not.toHaveBeenCalled();
  });

  it('Remove clears the selection without opening the picker', async () => {
    const user = userEvent.setup();
    const { onRemove, input } = renderDropzone({ file: csvFile() });
    const inputClicks = vi.fn();
    input.addEventListener('click', inputClicks);

    await user.click(screen.getByRole('button', { name: 'Remove selected file' }));

    expect(onRemove).toHaveBeenCalledTimes(1);
    expect(inputClicks).not.toHaveBeenCalled();
  });

  it('allows selecting the same file twice in a row', () => {
    const { onFile, input } = renderDropzone();
    const file = csvFile();

    fireEvent.change(input, { target: { files: [file] } });
    expect(onFile).toHaveBeenCalledTimes(1);
    expect(onFile).toHaveBeenLastCalledWith(file);
    expect(input.value).toBe('');

    fireEvent.change(input, { target: { files: [file] } });
    expect(onFile).toHaveBeenCalledTimes(2);
    expect(onFile).toHaveBeenLastCalledWith(file);
  });

  it('prevents selection while disabled', () => {
    const { onFile, input } = renderDropzone({ disabled: true });

    expect(input.disabled).toBe(true);
    expect(screen.getByRole('button', { name: 'Choose file' })).toBeDisabled();

    const dropzone = screen.getByText('Drag and drop a CSV file here').closest('.cg-dropzone')!;
    fireEvent.drop(dropzone, { dataTransfer: { files: [csvFile()] } });
    expect(onFile).not.toHaveBeenCalled();
  });

  it('labels the dropzone text and icon for the file input so clicking them opens the picker', async () => {
    const user = userEvent.setup();
    const { input } = renderDropzone();
    const inputClicks = vi.fn();
    input.addEventListener('click', inputClicks);

    const textLabel = screen.getByText('Drag and drop a CSV file here');
    expect(textLabel.tagName).toBe('LABEL');
    expect((textLabel as HTMLLabelElement).htmlFor).toBe(input.id);
    expect(input.id).not.toBe('');

    await user.click(textLabel);
    expect(inputClicks).toHaveBeenCalledTimes(1);
  });

  it('still accepts a dropped file', () => {
    const { onFile } = renderDropzone();
    const file = csvFile('dropped.csv');
    const dropzone = screen.getByText('Drag and drop a CSV file here').closest('.cg-dropzone')!;

    fireEvent.dragEnter(dropzone);
    expect(screen.getByText('Release to import')).toBeInTheDocument();
    fireEvent.drop(dropzone, { dataTransfer: { files: [file] } });

    expect(onFile).toHaveBeenCalledTimes(1);
    expect(onFile).toHaveBeenLastCalledWith(file);
  });
});
