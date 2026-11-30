/**
 * Add Expense — minimal accessible form.
 *
 * Added for task_whkrcpuz so the keyboard-navigation audit can drive a real
 * form between Dashboard and Settings. Not a feature-complete expense entry
 * flow; just enough to validate the a11y contract (labels, focus order,
 * Escape to cancel, no pointer-only interactions).
 */
import { useId, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import styles from './AddExpense.module.css';

export function AddExpense(): JSX.Element {
  const navigate = useNavigate();
  const [amount, setAmount] = useState('');
  const [category, setCategory] = useState('food');
  const [note, setNote] = useState('');
  const [saved, setSaved] = useState<boolean>(false);

  const amountId = useId();
  const categoryId = useId();
  const noteId = useId();

  const canSubmit = amount.trim().length > 0 && Number(amount) > 0;

  function onSubmit(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    if (!canSubmit) return;
    // The real API call is a later ticket; for now just surface a local
    // success state so the keyboard-nav test can verify the form submitted.
    setSaved(true);
  }

  function onKeyDown(event: React.KeyboardEvent<HTMLFormElement>): void {
    if (event.key === 'Escape') {
      event.preventDefault();
      navigate('/dashboard');
    }
  }

  return (
    <main
      className={styles.root}
      data-testid="add-expense-root"
      aria-labelledby="add-expense-heading"
    >
      <section className={styles.card}>
        <h1 id="add-expense-heading" className={styles.heading}>
          Add expense
        </h1>

        <form
          className={styles.form}
          onSubmit={onSubmit}
          onKeyDown={onKeyDown}
          noValidate
        >
          <div className={styles.field}>
            <label className={styles.label} htmlFor={amountId}>
              Amount
            </label>
            <input
              id={amountId}
              className={styles.input}
              type="number"
              inputMode="decimal"
              min="0"
              step="0.01"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              required
              data-testid="add-expense-amount"
            />
          </div>

          <div className={styles.field}>
            <label className={styles.label} htmlFor={categoryId}>
              Category
            </label>
            <select
              id={categoryId}
              className={styles.select}
              value={category}
              onChange={(e) => setCategory(e.target.value)}
              data-testid="add-expense-category"
            >
              <option value="food">Food</option>
              <option value="transit">Transit</option>
              <option value="rent">Rent</option>
              <option value="other">Other</option>
            </select>
          </div>

          <div className={styles.field}>
            <label className={styles.label} htmlFor={noteId}>
              Note (optional)
            </label>
            <input
              id={noteId}
              className={styles.input}
              type="text"
              value={note}
              onChange={(e) => setNote(e.target.value)}
              data-testid="add-expense-note"
            />
          </div>

          {saved && (
            <p
              className={styles.success}
              role="status"
              data-testid="add-expense-saved"
            >
              Expense saved.
            </p>
          )}

          <div className={styles.actions}>
            <button
              type="submit"
              className={styles.primary}
              disabled={!canSubmit}
              data-testid="add-expense-submit"
            >
              Save
            </button>
            <Link
              to="/settings"
              className={styles.secondary}
              data-testid="add-expense-next"
            >
              Go to settings
            </Link>
          </div>
        </form>
      </section>
    </main>
  );
}

export default AddExpense;
