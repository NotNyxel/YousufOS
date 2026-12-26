/** The pause marks (ۖ ۗ ۚ …) sit on the last letter of their word, as in a printed mushaf. The text has
 *  a space before them, and next to a space they came out in another font, small and beside the word.
 *  (Only that space goes; no letter or mark is touched.) */
export const onTheWord = (ayah) => ayah.replace(/ (?=[\u06D6-\u06DC])/g, "");
