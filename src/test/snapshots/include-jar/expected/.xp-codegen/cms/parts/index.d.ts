export type JarPart = import("./jar-part").JarPart;
export type LocalPart = import("./local-part").LocalPart;

export type PartMap = {
  "no.item.example:jar-part": JarPart;
  "no.item.example:local-part": LocalPart;
};
