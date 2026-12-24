import type { ChangeEvent } from 'react'

export type InputChange = ChangeEvent<HTMLInputElement | HTMLSelectElement>

/** Giá trị các ô nhập theo thuộc tính `name`. `V` là các ô có trong form. */
export const formValues = <V extends object>(form: HTMLFormElement) => Object.fromEntries(new FormData(form)) as V
