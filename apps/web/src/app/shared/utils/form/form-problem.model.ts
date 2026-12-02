/** Something wrong with the values: for one field, or for the form as a whole when `field` is absent. */
export interface FormProblem {
  readonly field?: string;
  readonly message: string;
}
