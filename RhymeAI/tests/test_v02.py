import unittest
from import_stress import convert
from rhyme import ru_tail,find,lookup,lexicons
from evaluate import evaluate

class V02Tests(unittest.TestCase):
    def test_import(self):
        self.assertEqual(list(convert(['собака\t4','молоко\t6','bad\t1','кот\t1','кот\t2','мама\t99','мама\tfoo'])),['соба́ка','молоко́','ко́т'])
    def test_stress_corrections(self):
        self.assertEqual(lookup('алгоритм'),{ru_tail('алгори́тм')})
        self.assertEqual(lookup('темнота'),{ru_tail('темнота́')})
    def test_expansion(self):
        self.assertGreater(len(lexicons()[0]),1100)
        r=find('квартал',40)
        self.assertIn('сигнал',r['ru']['exact'])
        self.assertNotIn('плакат',r['ru']['exact'])
    def test_cross_language_noise(self):
        words={w for w,_ in find('сюрприз',40)['en']['near']}
        self.assertIn('peace',words)
        self.assertNotIn('nice',words)
        self.assertNotIn('bar',{w for w,_ in find('квартал',40)['en']['near']})
    def test_holdout(self):
        a,b=evaluate()['MLP hybrid']
        self.assertGreaterEqual(a,10)
        self.assertEqual(b,12)
    def test_doubled_consonants(self):
        self.assertEqual(ru_tail('криста́лл'),ru_tail('фина́л'))

if __name__=='__main__': unittest.main()
